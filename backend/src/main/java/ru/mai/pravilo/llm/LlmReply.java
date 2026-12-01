package ru.mai.pravilo.llm;

/**
 * Ответ GigaChat: текст модели и finish_reason («stop» — закончила сама,
 * «length» — обрезана по лимиту токенов).
 */
public record LlmReply(String content, String finishReason) {
}
