package ru.mai.pravilo.ask;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import ru.mai.pravilo.llm.LlmUnavailableException;

/**
 * Ошибки /api/ask в том же формате ProblemDetail (code + detail), что и HistoryExceptionHandler.
 * Ошибки 400 по вопросу и X-Client-Id уже обрабатывает HistoryExceptionHandler.
 */
@RestControllerAdvice
public class AskExceptionHandler {

    /** GigaChat недоступен. Без стектрейса и без подробностей — только код и понятный текст. */
    @ExceptionHandler(LlmUnavailableException.class)
    public ProblemDetail handleLlmUnavailable(LlmUnavailableException exception) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "LLM_UNAVAILABLE", "Сервис временно недоступен");
    }

    /** Тело запроса — не JSON. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadableBody(HttpMessageNotReadableException exception) {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_BODY", "Некорректное тело запроса.");
    }

    private ProblemDetail problem(HttpStatus status, String code, String message) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, message);
        problem.setTitle(status.getReasonPhrase());
        problem.setProperty("code", code);
        return problem;
    }
}
