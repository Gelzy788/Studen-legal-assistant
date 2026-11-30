package ru.mai.pravilo.llm;

/** GigaChat не ответил: сеть, таймаут, ошибка сервера или авторизации. Клиент получает 503. */
public class LlmUnavailableException extends RuntimeException {

    public LlmUnavailableException(String message) {
        super(message);
    }
}
