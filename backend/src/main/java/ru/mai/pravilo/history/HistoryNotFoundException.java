package ru.mai.pravilo.history;

/** Запись не найдена или принадлежит другому анонимному клиенту. */
public class HistoryNotFoundException extends RuntimeException {

    public HistoryNotFoundException(String message) {
        super(message);
    }
}
