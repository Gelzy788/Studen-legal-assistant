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
import ru.mai.pravilo.llm.LlmReply;
import ru.mai.pravilo.llm.LlmUnavailableException;
import ru.mai.pravilo.search.CardHit;
import ru.mai.pravilo.search.CardSearchService;
import ru.mai.pravilo.university.University;
import ru.mai.pravilo.university.UniversityDirectory;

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
 * 1) проверка входа (вопрос, клиент, вуз) → 2) острая ситуация → 3) поиск карточек
 * выбранного вуза и федеральных → 4) GigaChat → 5) источники из БД по card_ids →
 * 6) сохранение в историю вместе с кодом вуза.
 */
@Service
public class AskService {

    private static final Logger log = LoggerFactory.getLogger(AskService.class);

    static final int MAX_QUESTION_LENGTH = 1000;
    static final String URGENT_TEXT = "В такой ситуации лучше сразу обратиться к человеку: "
            + "в деканат, студенческий офис или профком.";
    static final String JSON_RETRY_TEXT =
            "Верни ответ строго в формате JSON из инструкции, без текста до и после";
    static final String NOT_FOUND_TEXT = "В нашей базе нет ответа на этот вопрос. "
            + "Обратитесь в деканат, студенческий офис или профком.";

    private final HistoryService historyService;
    private final UrgentDetector urgentDetector;
    private final CardSearchService searchService;
    private final CardRepository cardRepository;
    private final UniversityDirectory universityDirectory;
    private final GigaChatClient gigaChatClient;
    private final ObjectMapper objectMapper;
    private final String systemPrompt;
    private final String disclaimer;
    private final String noUniversityHint;
    private final List<HistoryEntry.Contact> defaultContacts;

    public AskService(
            HistoryService historyService,
            UrgentDetector urgentDetector,
            CardSearchService searchService,
            CardRepository cardRepository,
            UniversityDirectory universityDirectory,
            GigaChatClient gigaChatClient,
            ObjectMapper objectMapper,
            @Value("classpath:prompts/system.txt") Resource systemPromptFile,
            @Value("${app.disclaimer}") String disclaimer,
            @Value("${app.default-contacts}") String defaultContacts,
            @Value("${app.no-university-hint}") String noUniversityHint
    ) throws IOException {
        this.historyService = historyService;
        this.urgentDetector = urgentDetector;
        this.searchService = searchService;
        this.cardRepository = cardRepository;
        this.universityDirectory = universityDirectory;
        this.gigaChatClient = gigaChatClient;
        this.objectMapper = objectMapper;
        this.systemPrompt = StreamUtils.copyToString(systemPromptFile.getInputStream(), StandardCharsets.UTF_8);
        this.disclaimer = disclaimer;
        this.noUniversityHint = noUniversityHint;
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
        University university = parseUniversity(request.university());
        String universityCode = university == null ? null : university.code();

        // 2. Острая ситуация — сразу к человеку, модель не вызываем.
        if (urgentDetector.isUrgent(question)) {
            log.info("Ответ URGENT");
            return save(clientId, question, universityCode, AnswerStatus.URGENT, URGENT_TEXT,
                    List.of(), defaultContacts);
        }

        // 3. Поиск карточек: федеральные нормы + выбранный вуз (не выбран — только федеральные).
        //    Ничего не нашли — «нет в базе», модель не вызываем.
        List<String> foundIds = searchService.search(question, universityCode).stream()
                .map(CardHit::id).toList();
        List<LegalCard> foundCards = cardRepository.findByIds(foundIds);
        if (foundCards.isEmpty()) {
            log.info("Ответ NOT_FOUND: поиск ничего не нашёл");
            return saveNotFound(clientId, question, universityCode);
        }

        // 4. GigaChat пересказывает найденные карточки. Ошибка/таймаут/не JSON и после повтора → 503 (LlmUnavailableException).
        String message = userMessage(question, university, foundCards);
        LlmReply reply = gigaChatClient.complete(systemPrompt, List.of(message));

        // 5. Источники — только из БД и только из найденных на шаге 3.
        LlmAnswer answer = LlmAnswer.parse(reply.content(), objectMapper);
        if (answer == null) {
            // Модель ответила текстом без JSON — один раз просим повторить строго в формате JSON.
            log.warn("Повторный запрос: нет JSON. finish_reason={}, текст (до 1000 симв.): {}",
                    reply.finishReason(), firstChars(reply.content(), 1000));
            reply = gigaChatClient.complete(systemPrompt, List.of(message, JSON_RETRY_TEXT));
            answer = LlmAnswer.parse(reply.content(), objectMapper);
        }
        if (answer == null) {
            // Сбой модели, а не «нет в базе»: честно отдаём 503, в историю не пишем.
            log.warn("Ответ модели не разобран как JSON и после повтора: finish_reason={}, текст (до 1000 симв.): {}",
                    reply.finishReason(), firstChars(reply.content(), 1000));
            throw new LlmUnavailableException("Ответ модели не разобран как JSON");
        }
        List<LegalCard> usedCards = cardsChosenByModel(answer, foundCards);
        if (usedCards.isEmpty()) {
            return saveNotFound(clientId, question, universityCode);
        }
        log.info("Ответ FOUND по карточкам {}", usedCards.stream().map(LegalCard::id).toList());
        String answerText = answer.answer().strip();
        if (university == null) {
            // Вуз не выбран: ответ только по федеральным нормам — подсказываем выбрать вуз.
            answerText = answerText + "\n\n" + noUniversityHint;
        }
        return save(clientId, question, universityCode, AnswerStatus.FOUND, answerText,
                toSources(usedCards), contactsOf(usedCards));
    }

    /** Пусто — вуз не выбран (null). Код не из app.universities (в т.ч. ALL) — 400 UNIVERSITY_UNKNOWN. */
    private University parseUniversity(String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            return null;
        }
        return universityDirectory.find(rawCode.trim())
                .orElseThrow(() -> new HistoryBadRequestException(
                        "UNIVERSITY_UNKNOWN", "Такого вуза нет в списке. Выберите вуз из списка."));
    }

    /**
     * Карточки, на которые сослалась модель. Пустой список (→ NOT_FOUND), если модель
     * ответила NOT_FOUND или назвала хотя бы один id, которого нет среди найденных.
     * Ответ не JSON сюда не доходит: это 503 (см. шаг 5 в ask).
     */
    private List<LegalCard> cardsChosenByModel(LlmAnswer answer, List<LegalCard> foundCards) {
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

    /**
     * Сообщение для модели: вуз студента, найденные карточки (id, вуз, цитата, пояснение, контакты) и вопрос.
     * Вуз карточки модель видит, чтобы не перенести правило одного вуза на другой.
     */
    private static String userMessage(String question, University university, List<LegalCard> cards) {
        StringBuilder text = new StringBuilder("Вуз студента: ")
                .append(university == null
                        ? "не выбран (переданы только федеральные нормы)"
                        : university.fullName() + " (код " + university.code() + ")")
                .append("\n\nКарточки из базы:\n");
        for (LegalCard card : cards) {
            text.append("\n[id: ").append(card.id()).append("]\n")
                    .append("Вуз карточки: ").append(cardOwner(card)).append('\n')
                    .append("Цитата: ").append(card.quote()).append('\n')
                    .append("Пояснение: ").append(card.summary()).append('\n')
                    .append("Куда обращаться: ").append(card.contacts()).append('\n');
        }
        text.append("\nВопрос студента: ").append(question);
        return text.toString();
    }

    private static String firstChars(String text, int limit) {
        if (text == null) {
            return "null";
        }
        return text.length() <= limit ? text : text.substring(0, limit) + "…";
    }

    private static String cardOwner(LegalCard card) {
        return UniversityDirectory.FEDERAL.equals(card.university())
                ? "ALL (федеральная норма, общая для всех вузов)"
                : card.university();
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
                        parseDate(card.checkedAt()),
                        card.university()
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

    private HistoryEntry saveNotFound(UUID clientId, String question, String university) {
        return save(clientId, question, university, AnswerStatus.NOT_FOUND, NOT_FOUND_TEXT,
                List.of(), defaultContacts);
    }

    private HistoryEntry save(UUID clientId, String question, String university, AnswerStatus status,
                              String answerText, List<HistoryEntry.Source> sources,
                              List<HistoryEntry.Contact> contacts) {
        return historyService.save(clientId,
                new NewHistoryEntry(question, university, status, answerText, sources, disclaimer, contacts));
    }
}
