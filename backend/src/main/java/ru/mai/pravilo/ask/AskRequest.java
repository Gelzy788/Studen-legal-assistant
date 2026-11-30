package ru.mai.pravilo.ask;

/**
 * Тело POST /api/ask: {"question": "...", "university": "MAI"}.
 * university необязателен: нет или пусто — вуз не выбран, поиск только по федеральным нормам (ALL).
 * Код не из app.universities → 400 UNIVERSITY_UNKNOWN.
 */
public record AskRequest(String question, String university) {
}
