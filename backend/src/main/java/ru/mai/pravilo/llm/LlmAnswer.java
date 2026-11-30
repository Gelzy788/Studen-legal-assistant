package ru.mai.pravilo.llm;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;

/** Ответ модели в формате {"answer": "...", "card_ids": ["..."]}. */
public record LlmAnswer(
        String answer,
        @JsonProperty("card_ids") List<String> cardIds
) {

    public static final String NOT_FOUND = "NOT_FOUND";

    /** Разбирает текст модели; null — если это не JSON нужного вида. */
    public static LlmAnswer parse(String modelText, ObjectMapper objectMapper) {
        if (modelText == null) {
            return null;
        }
        try {
            return objectMapper.readValue(stripCodeFence(modelText), LlmAnswer.class);
        } catch (Exception e) {
            return null;
        }
    }

    /** GigaChat иногда оборачивает JSON в ```json ... ``` — убираем обёртку. */
    static String stripCodeFence(String text) {
        String result = text.strip();
        if (result.startsWith("```")) {
            int firstLineEnd = result.indexOf('\n');
            result = firstLineEnd < 0 ? "" : result.substring(firstLineEnd + 1);
            if (result.endsWith("```")) {
                result = result.substring(0, result.length() - 3);
            }
        }
        return result.strip();
    }

    public boolean isNotFound() {
        return answer == null || answer.isBlank() || answer.strip().equals(NOT_FOUND)
                || cardIds == null || cardIds.isEmpty();
    }
}
