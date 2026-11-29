package ru.mai.pravilo.history;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Полная запись истории: снимок вопроса и ответа, который увидел студент.
 * clientId здесь нет намеренно: он не должен попадать в JSON-ответы.
 */
public record HistoryEntry(
        UUID id,
        String question,
        AnswerStatus status,
        String answerText,
        List<Source> sources,
        String disclaimer,
        List<Contact> contacts,
        OffsetDateTime createdAt
) {

    /** Источник ответа. Значения берутся из карточки базы знаний. */
    public record Source(
            String sourceId,
            String document,
            String clause,
            String quote,
            String url,
            String revision,
            LocalDate checkedAt
    ) {
    }

    /** Контакт, куда направить студента. */
    public record Contact(
            String organization,
            String contact,
            String sourceUrl
    ) {
    }
}
