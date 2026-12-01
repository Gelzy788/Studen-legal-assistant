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
        // Иногда GigaChat вместо JSON пишет просто «NOT_FOUND» — это тот же ответ «нет в базе».
        if (modelText.strip().equals(NOT_FOUND)) {
            return new LlmAnswer(NOT_FOUND, List.of());
        }
        try {
            return objectMapper.readValue(extractJson(modelText), LlmAnswer.class);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * GigaChat иногда пишет текст до или после JSON или оборачивает его в ```json ... ```.
     * Берём кусок от первой «{» до последней «}»; скобок нет — возвращаем текст как есть.
     */
    static String extractJson(String text) {
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end < start) {
            return text.strip();
        }
        return text.substring(start, end + 1);
    }

    public boolean isNotFound() {
        return answer == null || answer.isBlank() || answer.strip().equals(NOT_FOUND)
                || cardIds == null || cardIds.isEmpty();
    }
}
