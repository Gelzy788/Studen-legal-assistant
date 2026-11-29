package ru.mai.pravilo.history;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Бизнес-правила истории: проверка входа, изоляция по client_id, сохранение снимка ответа. */
@Service
public class HistoryService {

    private static final int MAX_LIMIT = 100;

    private final HistoryRepository historyRepository;

    public HistoryService(HistoryRepository historyRepository) {
        this.historyRepository = historyRepository;
    }

    public HistoryPage list(String rawClientId, int limit, int offset) {
        UUID clientId = parseClientId(rawClientId);
        validatePage(limit, offset);
        return historyRepository.findPage(clientId, limit, offset);
    }

    public HistoryEntry get(String rawClientId, String rawEntryId) {
        UUID clientId = parseClientId(rawClientId);
        UUID entryId = parseEntryId(rawEntryId);
        return historyRepository.findByIdAndClient(entryId, clientId)
                .orElseThrow(() -> new HistoryNotFoundException("Запись истории не найдена."));
    }

    /**
     * Сохраняет завершённый ответ в историю. Вызывается серверным кодом ответов
     * на вопросы, а не публичным REST-клиентом.
     */
    @Transactional
    public HistoryEntry save(UUID clientId, NewHistoryEntry entry) {
        if (clientId == null) {
            throw new HistoryBadRequestException(
                    "CLIENT_ID_REQUIRED",
                    "Не передан анонимный идентификатор клиента."
            );
        }
        if (entry == null) {
            throw new IllegalArgumentException("Не переданы данные истории.");
        }

        String question = normalizeQuestion(entry.question());
        validateEntry(entry);

        UUID id = UUID.randomUUID();
        return historyRepository.insert(id, clientId, question, entry);
    }

    public UUID parseClientId(String rawClientId) {
        if (rawClientId == null || rawClientId.isBlank()) {
            throw new HistoryBadRequestException(
                    "CLIENT_ID_REQUIRED",
                    "Не передан анонимный идентификатор клиента."
            );
        }
        try {
            return UUID.fromString(rawClientId.trim());
        } catch (IllegalArgumentException exception) {
            throw new HistoryBadRequestException(
                    "CLIENT_ID_INVALID",
                    "Некорректный анонимный идентификатор клиента."
            );
        }
    }

    private UUID parseEntryId(String rawEntryId) {
        if (rawEntryId == null || rawEntryId.isBlank()) {
            throw new HistoryBadRequestException(
                    "INVALID_HISTORY_ID",
                    "Некорректный идентификатор записи истории."
            );
        }
        try {
            return UUID.fromString(rawEntryId.trim());
        } catch (IllegalArgumentException exception) {
            throw new HistoryBadRequestException(
                    "INVALID_HISTORY_ID",
                    "Некорректный идентификатор записи истории."
            );
        }
    }

    private void validatePage(int limit, int offset) {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new HistoryBadRequestException(
                    "INVALID_LIMIT",
                    "Параметр limit должен быть от 1 до " + MAX_LIMIT + "."
            );
        }
        if (offset < 0) {
            throw new HistoryBadRequestException(
                    "INVALID_OFFSET",
                    "Параметр offset не может быть отрицательным."
            );
        }
    }

    private String normalizeQuestion(String question) {
        if (question == null || question.isBlank()) {
            throw new HistoryBadRequestException("QUESTION_BLANK", "Напишите вопрос.");
        }
        return question.trim();
    }

    private void validateEntry(NewHistoryEntry entry) {
        if (entry.status() == null) {
            throw new IllegalArgumentException("Не передан статус ответа.");
        }
        if (entry.answerText() == null || entry.answerText().isBlank()) {
            throw new IllegalArgumentException("Не передан текст ответа.");
        }
        if (entry.disclaimer() == null || entry.disclaimer().isBlank()) {
            throw new IllegalArgumentException("Не передан дисклеймер.");
        }
        if (entry.status() == AnswerStatus.FOUND && entry.sources().isEmpty()) {
            throw new IllegalArgumentException("Статус FOUND требует хотя бы один источник.");
        }
        if (entry.status() == AnswerStatus.NOT_FOUND && !entry.sources().isEmpty()) {
            throw new IllegalArgumentException("Статус NOT_FOUND не должен содержать источники.");
        }
    }
}
