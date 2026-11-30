package ru.mai.pravilo.history;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Краткая запись для списка истории. university — код вуза на момент вопроса, null — не выбран. */
public record HistorySummary(
        UUID id,
        String question,
        String university,
        AnswerStatus status,
        OffsetDateTime createdAt
) {
}
