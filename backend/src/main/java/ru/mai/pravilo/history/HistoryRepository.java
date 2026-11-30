package ru.mai.pravilo.history;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Все SQL-запросы истории. Параметры передаются только через placeholders. */
@Repository
public class HistoryRepository {

    private static final TypeReference<List<HistoryEntry.Source>> SOURCES_TYPE =
            new TypeReference<List<HistoryEntry.Source>>() {
            };
    private static final TypeReference<List<HistoryEntry.Contact>> CONTACTS_TYPE =
            new TypeReference<List<HistoryEntry.Contact>>() {
            };

    private static final String INSERT_SQL = """
            INSERT INTO question_history
                (id, client_id, question, university, status, answer_text, disclaimer, sources, contacts)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb)
            RETURNING created_at
            """;

    private static final String SELECT_PAGE_SQL = """
            SELECT id, question, university, status, created_at
            FROM question_history
            WHERE client_id = ?
            ORDER BY created_at DESC, id DESC
            LIMIT ? OFFSET ?
            """;

    private static final String COUNT_SQL = """
            SELECT count(*)
            FROM question_history
            WHERE client_id = ?
            """;

    private static final String SELECT_ONE_SQL = """
            SELECT id, question, university, status, answer_text, disclaimer, sources, contacts, created_at
            FROM question_history
            WHERE id = ? AND client_id = ?
            """;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public HistoryRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public HistoryEntry insert(UUID id, UUID clientId, String question, NewHistoryEntry entry) {
        String sourcesJson = toJson(entry.sources());
        String contactsJson = toJson(entry.contacts());

        OffsetDateTime createdAt = jdbcTemplate.queryForObject(
                INSERT_SQL,
                (rs, rowNum) -> rs.getObject("created_at", OffsetDateTime.class),
                id,
                clientId,
                question,
                entry.university(),
                entry.status().name(),
                entry.answerText(),
                entry.disclaimer(),
                sourcesJson,
                contactsJson
        );

        return new HistoryEntry(
                id,
                question,
                entry.university(),
                entry.status(),
                entry.answerText(),
                entry.sources(),
                entry.disclaimer(),
                entry.contacts(),
                createdAt
        );
    }

    public HistoryPage findPage(UUID clientId, int limit, int offset) {
        List<HistorySummary> items = jdbcTemplate.query(
                SELECT_PAGE_SQL,
                summaryRowMapper(),
                clientId,
                limit,
                offset
        );
        Long total = jdbcTemplate.queryForObject(COUNT_SQL, Long.class, clientId);

        return new HistoryPage(items, total == null ? 0 : total, limit, offset);
    }

    public Optional<HistoryEntry> findByIdAndClient(UUID id, UUID clientId) {
        List<HistoryEntry> entries = jdbcTemplate.query(
                SELECT_ONE_SQL,
                entryRowMapper(),
                id,
                clientId
        );
        return entries.stream().findFirst();
    }

    private RowMapper<HistorySummary> summaryRowMapper() {
        return (rs, rowNum) -> new HistorySummary(
                rs.getObject("id", UUID.class),
                rs.getString("question"),
                rs.getString("university"),
                AnswerStatus.valueOf(rs.getString("status")),
                rs.getObject("created_at", OffsetDateTime.class)
        );
    }

    private RowMapper<HistoryEntry> entryRowMapper() {
        return (rs, rowNum) -> new HistoryEntry(
                rs.getObject("id", UUID.class),
                rs.getString("question"),
                rs.getString("university"),
                AnswerStatus.valueOf(rs.getString("status")),
                rs.getString("answer_text"),
                fromJson(rs.getString("sources"), SOURCES_TYPE),
                rs.getString("disclaimer"),
                fromJson(rs.getString("contacts"), CONTACTS_TYPE),
                rs.getObject("created_at", OffsetDateTime.class)
        );
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Не удалось сериализовать данные истории", exception);
        }
    }

    private <T> T fromJson(String json, TypeReference<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Не удалось прочитать данные истории", exception);
        }
    }
}
