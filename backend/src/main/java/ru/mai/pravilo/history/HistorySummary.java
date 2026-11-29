package ru.mai.pravilo.history;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Краткая запись для списка истории. */
public record HistorySummary(
        UUID id,
        String question,
        AnswerStatus status,
        OffsetDateTime createdAt
) {
}
