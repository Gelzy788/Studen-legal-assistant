package ru.mai.pravilo.ask;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.io.ByteArrayResource;
import ru.mai.pravilo.card.CardRepository;
import ru.mai.pravilo.card.LegalCard;
import ru.mai.pravilo.history.AnswerStatus;
import ru.mai.pravilo.history.HistoryService;
import ru.mai.pravilo.history.NewHistoryEntry;
import ru.mai.pravilo.llm.GigaChatClient;
import ru.mai.pravilo.llm.LlmReply;
import ru.mai.pravilo.llm.LlmUnavailableException;
import ru.mai.pravilo.search.CardHit;
import ru.mai.pravilo.search.CardSearchService;
import ru.mai.pravilo.university.UniversityDirectory;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Если модель ответила текстом без JSON — один повторный запрос; снова без JSON → 503. */
class AskServiceRetryTest {

    private static final String QUESTION = "Кому дают место в общежитии?";
    private static final String TEXT_REPLY = "Место дают нуждающимся студентам.";
    private static final String JSON_REPLY =
            "{\"answer\": \"Место дают нуждающимся студентам.\", \"card_ids\": [\"fed-18\"]}";

    private final HistoryService historyService = mock(HistoryService.class);
    private final CardSearchService searchService = mock(CardSearchService.class);
    private final CardRepository cardRepository = mock(CardRepository.class);
    private final GigaChatClient gigaChatClient = mock(GigaChatClient.class);
    private AskService askService;

    @BeforeEach
    void setUp() throws Exception {
        LegalCard card = new LegalCard("fed-18", "ALL", "общежитие", "273-FZ", "Документ", "ст. 39",
                "https://example.org", "ред.", "2026-12-01", "общежитие", "деканат", "Цитата", "Пояснение");
        when(historyService.parseClientId(anyString())).thenReturn(UUID.randomUUID());
        when(searchService.search(anyString(), any())).thenReturn(List.of(new CardHit("fed-18", "ALL", "ст. 39", 0.5)));
        when(cardRepository.findByIds(anyList())).thenReturn(List.of(card));

        askService = new AskService(
                historyService,
                new UrgentDetector(List.of("отчислят")),
                searchService,
                cardRepository,
                new UniversityDirectory(),
                gigaChatClient,
                new ObjectMapper(),
                new ByteArrayResource("системный промт".getBytes()),
                "дисклеймер",
                "деканат, профком",
                "выберите вуз"
        );
    }

    @Test
    void textThenJson_isFound() {
        when(gigaChatClient.complete(anyString(), anyList()))
                .thenReturn(new LlmReply(TEXT_REPLY, "stop"))
                .thenReturn(new LlmReply(JSON_REPLY, "stop"));

        askService.ask(UUID.randomUUID().toString(), new AskRequest(QUESTION, null));

        ArgumentCaptor<NewHistoryEntry> saved = ArgumentCaptor.forClass(NewHistoryEntry.class);
        verify(historyService).save(any(), saved.capture());
        assertEquals(AnswerStatus.FOUND, saved.getValue().status());
        // Второй запрос: то же сообщение пользователя + просьба вернуть JSON.
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> messages = ArgumentCaptor.forClass(List.class);
        verify(gigaChatClient, times(2)).complete(eq("системный промт"), messages.capture());
        List<String> first = messages.getAllValues().get(0);
        assertEquals(List.of(first.get(0), AskService.JSON_RETRY_TEXT), messages.getAllValues().get(1));
    }

    @Test
    void textTwice_is503() {
        when(gigaChatClient.complete(anyString(), anyList()))
                .thenReturn(new LlmReply(TEXT_REPLY, "stop"));

        assertThrows(LlmUnavailableException.class,
                () -> askService.ask(UUID.randomUUID().toString(), new AskRequest(QUESTION, null)));

        verify(gigaChatClient, times(2)).complete(anyString(), anyList());
        verify(historyService, never()).save(any(), any());
    }
}
