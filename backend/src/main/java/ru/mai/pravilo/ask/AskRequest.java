package ru.mai.pravilo.ask;

/** Тело POST /api/ask: {"question": "..."}. */
public record AskRequest(String question) {
}
