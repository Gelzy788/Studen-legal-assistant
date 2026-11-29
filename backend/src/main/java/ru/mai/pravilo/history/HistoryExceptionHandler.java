package ru.mai.pravilo.history;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Превращает ошибки истории в единый JSON-формат ProblemDetail. */
@RestControllerAdvice
public class HistoryExceptionHandler {

    @ExceptionHandler(HistoryBadRequestException.class)
    public ProblemDetail handleBadRequest(HistoryBadRequestException exception) {
        return problem(HttpStatus.BAD_REQUEST, exception.getCode(), exception.getMessage());
    }

    @ExceptionHandler(HistoryNotFoundException.class)
    public ProblemDetail handleNotFound(HistoryNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "HISTORY_NOT_FOUND", exception.getMessage());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_PARAMETER", "Некорректный параметр запроса.");
    }

    private ProblemDetail problem(HttpStatus status, String code, String message) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, message);
        problem.setTitle(status.getReasonPhrase());
        problem.setProperty("code", code);
        return problem;
    }
}
