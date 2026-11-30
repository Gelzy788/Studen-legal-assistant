package ru.mai.pravilo.ask;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;
import ru.mai.pravilo.card.CardRepository;
import ru.mai.pravilo.card.LegalCard;
import ru.mai.pravilo.history.AnswerStatus;
import ru.mai.pravilo.history.HistoryBadRequestException;
import ru.mai.pravilo.history.HistoryEntry;
import ru.mai.pravilo.history.HistoryService;
import ru.mai.pravilo.history.NewHistoryEntry;
import ru.mai.pravilo.llm.GigaChatClient;
import ru.mai.pravilo.llm.LlmAnswer;
import ru.mai.pravilo.search.CardHit;
import ru.mai.pravilo.search.CardSearchService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Главная логика POST /api/ask, строго по шагам:
 * 1) проверка входа → 2) острая ситуация → 3) поиск карточек → 4) GigaChat →
 * 5) источники из БД по card_ids → 6) сохранение в историю.
 */
@Service
public class AskService {

    private static final Logger log = LoggerFactory.getLogger(AskService.class);

    static final int MAX_QUESTION_LENGTH = 1000;
    static final String URGENT_TEXT = "В такой ситуации лучше сразу обратиться к человеку: "
            + "в деканат, студенческий офис или профком.";
    static final String NOT_FOUND_TEXT = "В нашей базе нет ответа на этот вопрос. "
            + "Обратитесь в деканат, студенческий офис или профком.";

    private final HistoryService historyService;
    private final UrgentDetector urgentDetector;
    private final CardSearchService searchService;
    private final CardRepository cardRepository;
    private final GigaChatClient gigaChatClient;
    private final ObjectMapper objectMapper;
    private final String systemPrompt;
    private final String disclaimer;
    private final List<HistoryEntry.Contact> defaultContacts;

    public AskService(
            HistoryService historyService,
            UrgentDetector urgentDetector,
            CardSearchService searchService,
            CardRepository cardRepository,
            GigaChatClient gigaChatClient,
            ObjectMapper objectMapper,
            @Value("classpath:prompts/system.txt") Resource systemPromptFile,
            @Value("${app.disclaimer}") String disclaimer,
            @Value("${app.default-contacts}") String defaultContacts
    ) throws IOException {
        this.historyService = historyService;
        this.urgentDetector = urgentDetector;
        this.searchService = searchService;
        this.cardRepository = cardRepository;
        this.gigaChatClient = gigaChatClient;
        this.objectMapper = objectMapper;
        this.systemPrompt = StreamUtils.copyToString(systemPromptFile.getInputStream(), StandardCharsets.UTF_8);
        this.disclaimer = disclaimer;
        this.defaultContacts = parseContacts(List.of(defaultContacts));
    }

    public HistoryEntry ask(String rawClientId, AskRequest request) {
        // 1. Проверка входа. Ошибки → 400 через HistoryExceptionHandler, в историю не пишем.
        String question = request == null ? null : request.question();
        if (question == null || question.isBlank()) {
            throw new HistoryBadRequestException("QUESTION_BLANK", "Напишите вопрос.");
        }
        question = question.trim();
        if (question.length() > MAX_QUESTION_LENGTH) {
            throw new HistoryBadRequestException(
                    "QUESTION_TOO_LONG",
                    "Вопрос длиннее " + MAX_QUESTION_LENGTH + " символов. Сократите его."
            );
        }
        UUID clientId = historyService.parseClientId(rawClientId);

        // 2. Острая ситуация — сразу к человеку, модель не вызываем.
        if (urgentDetector.isUrgent(question)) {
            log.info("Ответ URGENT");
            return save(clientId, question, AnswerStatus.URGENT, URGENT_TEXT, List.of(), defaultContacts);
        }

        // 3. Поиск карточек: федеральные нормы + выбранный вуз (не выбран — только федеральные).
        //    Ничего не нашли — «нет в базе», модель не вызываем.
        String university = request.university() == null || request.university().isBlank()
                ? null : request.university().trim();
        List<String> foundIds = searchService.search(question, university).stream().map(CardHit::id).toList();
        List<LegalCard> foundCards = cardRepository.findByIds(foundIds);
        if (foundCards.isEmpty()) {
            log.info("Ответ NOT_FOUND: поиск ничего не нашёл");
            return saveNotFound(clientId, question);
        }

        // 4. GigaChat пересказывает найденные карточки. Ошибка/таймаут → 503 (LlmUnavailableException).
        String modelText = gigaChatClient.complete(systemPrompt, userMessage(question, foundCards));

        // 5. Источники — только из БД и только из найденных на шаге 3.
        LlmAnswer answer = LlmAnswer.parse(modelText, objectMapper);
        List<LegalCard> usedCards = cardsChosenByModel(answer, foundCards);
        if (usedCards.isEmpty()) {
            return saveNotFound(clientId, question);
        }
        log.info("Ответ FOUND по карточкам {}", usedCards.stream().map(LegalCard::id).toList());
        return save(clientId, question, AnswerStatus.FOUND, answer.answer().strip(),
                toSources(usedCards), contactsOf(usedCards));
    }

    /**
     * Карточки, на которые сослалась модель. Пустой список (→ NOT_FOUND), если модель:
     * ответила не JSON, ответила NOT_FOUND или назвала хотя бы один id, которого нет среди найденных.
     */
    private List<LegalCard> cardsChosenByModel(LlmAnswer answer, List<LegalCard> foundCards) {
        if (answer == null) {
            log.info("Ответ NOT_FOUND: ответ модели не разобран как JSON");
            return List.of();
        }
        if (answer.isNotFound()) {
            log.info("Ответ NOT_FOUND: модель сказала, что карточек недостаточно");
            return List.of();
        }
        Map<String, LegalCard> foundById = new LinkedHashMap<>();
        foundCards.forEach(card -> foundById.put(card.id(), card));

        List<LegalCard> used = new ArrayList<>();
        for (String id : new LinkedHashSet<>(answer.cardIds())) {
            LegalCard card = foundById.get(id);
            if (card == null) {
                log.info("Ответ NOT_FOUND: модель назвала чужой id карточки «{}»", id);
                return List.of();
            }
            used.add(card);
        }
        return used;
    }

    /** Сообщение для модели: только найденные карточки (id, цитата, пояснение, контакты) и вопрос. */
    private static String userMessage(String question, List<LegalCard> cards) {
        StringBuilder text = new StringBuilder("Карточки из базы:\n");
        for (LegalCard card : cards) {
            text.append("\n[id: ").append(card.id()).append("]\n")
                    .append("Цитата: ").append(card.quote()).append('\n')
                    .append("Пояснение: ").append(card.summary()).append('\n')
                    .append("Куда обращаться: ").append(card.contacts()).append('\n');
        }
        text.append("\nВопрос студента: ").append(question);
        return text.toString();
    }

    private static List<HistoryEntry.Source> toSources(List<LegalCard> cards) {
        return cards.stream()
                .map(card -> new HistoryEntry.Source(
                        card.id(),
                        card.document(),
                        card.point(),
                        card.quote(),
                        card.url(),
                        card.edition(),
                        parseDate(card.checkedAt())
                ))
                .toList();
    }

    /** Контакты из карточек; если в карточках пусто — деканат, студенческий офис, профком. */
    private List<HistoryEntry.Contact> contactsOf(List<LegalCard> cards) {
        List<HistoryEntry.Contact> contacts = parseContacts(cards.stream().map(LegalCard::contacts).toList());
        return contacts.isEmpty() ? defaultContacts : contacts;
    }

    /** «деканат, студенческий офис, профком» → [{organization: деканат}, ...] без повторов. */
    private static List<HistoryEntry.Contact> parseContacts(List<String> commaSeparatedLists) {
        Set<String> names = new LinkedHashSet<>();
        for (String list : commaSeparatedLists) {
            if (list == null) {
                continue;
            }
            Arrays.stream(list.split(","))
                    .map(String::trim)
                    .filter(name -> !name.isEmpty())
                    .forEach(names::add);
        }
        return names.stream()
                .map(name -> new HistoryEntry.Contact(name, null, null))
                .toList();
    }

    private static LocalDate parseDate(String text) {
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private HistoryEntry saveNotFound(UUID clientId, String question) {
        return save(clientId, question, AnswerStatus.NOT_FOUND, NOT_FOUND_TEXT, List.of(), defaultContacts);
    }

    private HistoryEntry save(UUID clientId, String question, AnswerStatus status, String answerText,
                              List<HistoryEntry.Source> sources, List<HistoryEntry.Contact> contacts) {
        return historyService.save(clientId,
                new NewHistoryEntry(question, status, answerText, sources, disclaimer, contacts));
    }
}
