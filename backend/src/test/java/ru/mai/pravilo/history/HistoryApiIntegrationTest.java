package ru.mai.pravilo.history;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Интеграционный тест на реальном PostgreSQL 16 из Testcontainers:
 * проверяет schema.sql, JSONB, изоляцию и REST-контракт.
 * Без Docker тест пропускается, а не падает.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class HistoryApiIntegrationTest {

    @Container
    static PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private HistoryService historyService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void emptyHistoryReturnsEmptyPage() throws Exception {
        UUID clientId = UUID.randomUUID();

        mockMvc.perform(get("/api/history").header("X-Client-Id", clientId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.limit").value(50))
                .andExpect(jsonPath("$.offset").value(0))
                .andExpect(jsonPath("$.clientId").doesNotExist());
    }

    @Test
    void savesAndReturnsFullEntry() throws Exception {
        UUID clientId = UUID.randomUUID();
        HistoryEntry saved = historyService.save(clientId, foundEntry("Сколько раз можно пересдавать экзамен?"));

        mockMvc.perform(get("/api/history").header("X-Client-Id", clientId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(saved.id().toString()))
                .andExpect(jsonPath("$.items[0].question").value("Сколько раз можно пересдавать экзамен?"))
                .andExpect(jsonPath("$.items[0].status").value("FOUND"))
                .andExpect(jsonPath("$.items[0].clientId").doesNotExist());

        mockMvc.perform(get("/api/history/{id}", saved.id()).header("X-Client-Id", clientId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(saved.id().toString()))
                .andExpect(jsonPath("$.question").value("Сколько раз можно пересдавать экзамен?"))
                .andExpect(jsonPath("$.status").value("FOUND"))
                .andExpect(jsonPath("$.answerText").value("Тестовый ответ."))
                .andExpect(jsonPath("$.disclaimer").value("Тестовый дисклеймер."))
                .andExpect(jsonPath("$.sources[0].sourceId").value("TEST-01"))
                .andExpect(jsonPath("$.sources[0].quote").value("Тестовая цитата."))
                .andExpect(jsonPath("$.sources[0].checkedAt").isNotEmpty())
                .andExpect(jsonPath("$.contacts[0].organization").value("Деканат"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.clientId").doesNotExist());
    }

    @Test
    void anotherClientCannotSeeHistory() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        HistoryEntry saved = historyService.save(owner, foundEntry("Тестовый вопрос?"));

        mockMvc.perform(get("/api/history").header("X-Client-Id", stranger))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        mockMvc.perform(get("/api/history/{id}", saved.id()).header("X-Client-Id", stranger))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("HISTORY_NOT_FOUND"));
    }

    @Test
    void rejectsMissingAndInvalidClientId() throws Exception {
        mockMvc.perform(get("/api/history"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CLIENT_ID_REQUIRED"));

        mockMvc.perform(get("/api/history").header("X-Client-Id", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CLIENT_ID_INVALID"));
    }

    @Test
    void rejectsInvalidHistoryIdAndPagination() throws Exception {
        UUID clientId = UUID.randomUUID();

        mockMvc.perform(get("/api/history/not-a-uuid").header("X-Client-Id", clientId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_HISTORY_ID"));

        mockMvc.perform(get("/api/history").header("X-Client-Id", clientId).param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LIMIT"));

        mockMvc.perform(get("/api/history").header("X-Client-Id", clientId).param("offset", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_OFFSET"));
    }

    @Test
    void rejectsBlankQuestionAndDoesNotSaveIt() {
        UUID clientId = UUID.randomUUID();

        assertThatThrownBy(() -> historyService.save(clientId, foundEntry("   \t\n")))
                .isInstanceOf(HistoryBadRequestException.class)
                .hasMessage("Напишите вопрос.");

        HistoryPage page = historyService.list(clientId.toString(), 50, 0);
        assertThat(page.total()).isZero();
    }

    @Test
    void rejectsFoundWithoutSources() {
        UUID clientId = UUID.randomUUID();
        NewHistoryEntry entry = new NewHistoryEntry(
                "Тестовый вопрос?",
                AnswerStatus.FOUND,
                "Тестовый ответ.",
                List.of(),
                "Тестовый дисклеймер.",
                List.of(contact())
        );

        assertThatThrownBy(() -> historyService.save(clientId, entry))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Статус FOUND требует хотя бы один источник.");
    }

    @Test
    void supportsNotFoundAndUrgentStatuses() throws Exception {
        UUID clientId = UUID.randomUUID();
        HistoryEntry notFound = historyService.save(clientId, new NewHistoryEntry(
                "Вопрос вне базы?",
                AnswerStatus.NOT_FOUND,
                "Ответа в базе нет.",
                List.of(),
                "Тестовый дисклеймер.",
                List.of(contact())
        ));
        HistoryEntry urgent = historyService.save(clientId, new NewHistoryEntry(
                "Срочный вопрос?",
                AnswerStatus.URGENT,
                "Обратитесь к человеку.",
                List.of(),
                "Тестовый дисклеймер.",
                List.of(contact())
        ));

        mockMvc.perform(get("/api/history/{id}", notFound.id()).header("X-Client-Id", clientId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NOT_FOUND"))
                .andExpect(jsonPath("$.sources").isEmpty());

        mockMvc.perform(get("/api/history/{id}", urgent.id()).header("X-Client-Id", clientId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("URGENT"))
                .andExpect(jsonPath("$.contacts[0].organization").value("Деканат"));
    }

    @Test
    void supportsPagination() {
        UUID clientId = UUID.randomUUID();
        historyService.save(clientId, foundEntry("Вопрос 1"));
        historyService.save(clientId, foundEntry("Вопрос 2"));
        historyService.save(clientId, foundEntry("Вопрос 3"));

        HistoryPage firstPage = historyService.list(clientId.toString(), 2, 0);
        assertThat(firstPage.total()).isEqualTo(3);
        assertThat(firstPage.items()).hasSize(2);

        HistoryPage secondPage = historyService.list(clientId.toString(), 2, 2);
        assertThat(secondPage.total()).isEqualTo(3);
        assertThat(secondPage.items()).hasSize(1);
    }

    @Test
    void savesUniversityOfQuestionAndSource() throws Exception {
        UUID clientId = UUID.randomUUID();
        HistoryEntry saved = historyService.save(clientId, new NewHistoryEntry(
                "Сколько раз можно пересдавать экзамен?",
                "MAI",
                AnswerStatus.FOUND,
                "Тестовый ответ.",
                List.of(new HistoryEntry.Source("mai-01", "Документ МАИ", "п. 1", "Цитата.",
                        "https://example.org/mai", "редакция", LocalDate.of(2026, 11, 29), "MAI")),
                "Тестовый дисклеймер.",
                List.of(contact())
        ));

        mockMvc.perform(get("/api/history").header("X-Client-Id", clientId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].university").value("MAI"));
        mockMvc.perform(get("/api/history/{id}", saved.id()).header("X-Client-Id", clientId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.university").value("MAI"))
                .andExpect(jsonPath("$.sources[0].university").value("MAI"));
    }

    @Test
    void oldEntryWithoutUniversityReadsAsNull() throws Exception {
        UUID clientId = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        // Запись «как до выбора вуза»: колонка university пустая, в источнике нет поля university.
        jdbcTemplate.update("""
                INSERT INTO question_history (id, client_id, question, status, answer_text, disclaimer, sources)
                VALUES (?, ?, 'Старый вопрос?', 'FOUND', 'Ответ.', 'Дисклеймер.',
                        '[{"sourceId":"fed-01","document":"Закон","clause":"ст. 1","quote":"Цитата.",
                           "url":"https://example.org","revision":null,"checkedAt":null}]'::jsonb)
                """, id, clientId);

        mockMvc.perform(get("/api/history/{id}", id).header("X-Client-Id", clientId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.university").doesNotExist())
                .andExpect(jsonPath("$.sources[0].sourceId").value("fed-01"))
                .andExpect(jsonPath("$.sources[0].university").doesNotExist());
    }

    private static NewHistoryEntry foundEntry(String question) {
        return new NewHistoryEntry(
                question,
                AnswerStatus.FOUND,
                "Тестовый ответ.",
                List.of(new HistoryEntry.Source(
                        "TEST-01",
                        "Тестовый документ",
                        "п. 1",
                        "Тестовая цитата.",
                        "https://example.org/test",
                        "тестовая редакция",
                        LocalDate.of(2026, 11, 29)
                )),
                "Тестовый дисклеймер.",
                List.of(contact())
        );
    }

    private static HistoryEntry.Contact contact() {
        return new HistoryEntry.Contact("Деканат", "Тестовый контакт", "https://example.org/contact");
    }
}
