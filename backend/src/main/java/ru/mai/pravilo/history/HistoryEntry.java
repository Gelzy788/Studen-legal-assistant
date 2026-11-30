package ru.mai.pravilo.history;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Полная запись истории: снимок вопроса и ответа, который увидел студент.
 * clientId здесь нет намеренно: он не должен попадать в JSON-ответы.
 * university — код вуза на момент вопроса (MAI, …); null — вуз не выбран
 * или запись сделана до появления выбора вуза.
 */
public record HistoryEntry(
        UUID id,
        String question,
        String university,
        AnswerStatus status,
        String answerText,
        List<Source> sources,
        String disclaimer,
        List<Contact> contacts,
        OffsetDateTime createdAt
) {

    /**
     * Источник ответа. Значения берутся из карточки базы знаний.
     * university — чей документ: код вуза карточки (MAI, …) или ALL для федеральной нормы.
     * В старых записях истории поля нет — при чтении будет null.
     */
    public record Source(
            String sourceId,
            String document,
            String clause,
            String quote,
            String url,
            String revision,
            LocalDate checkedAt,
            String university
    ) {

        /** Источник без кода вуза — как в записях до появления выбора вуза. */
        public Source(String sourceId, String document, String clause, String quote,
                      String url, String revision, LocalDate checkedAt) {
            this(sourceId, document, clause, quote, url, revision, checkedAt, null);
        }
    }

    /** Контакт, куда направить студента. */
    public record Contact(
            String organization,
            String contact,
            String sourceUrl
    ) {
    }
}
