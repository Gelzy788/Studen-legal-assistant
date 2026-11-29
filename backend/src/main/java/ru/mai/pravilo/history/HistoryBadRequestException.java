package ru.mai.pravilo.history;

/** Ошибка входных данных истории; code уходит клиенту для машинной обработки. */
public class HistoryBadRequestException extends RuntimeException {

    private final String code;

    public HistoryBadRequestException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
