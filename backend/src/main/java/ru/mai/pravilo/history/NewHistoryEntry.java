package ru.mai.pravilo.history;

import java.util.List;

/**
 * Данные для сохранения истории. Используется серверным кодом ответов на вопросы,
 * а не публичным REST-клиентом. university — код вуза на момент вопроса, null — вуз не выбран.
 */
public record NewHistoryEntry(
        String question,
        String university,
        AnswerStatus status,
        String answerText,
        List<HistoryEntry.Source> sources,
        String disclaimer,
        List<HistoryEntry.Contact> contacts
) {

    public NewHistoryEntry {
        sources = sources == null ? List.of() : List.copyOf(sources);
        contacts = contacts == null ? List.of() : List.copyOf(contacts);
    }

    /** Запись без вуза (вуз не выбран). */
    public NewHistoryEntry(String question, AnswerStatus status, String answerText,
                           List<HistoryEntry.Source> sources, String disclaimer,
                           List<HistoryEntry.Contact> contacts) {
        this(question, null, status, answerText, sources, disclaimer, contacts);
    }
}
