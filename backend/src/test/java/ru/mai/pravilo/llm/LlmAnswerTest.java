package ru.mai.pravilo.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Разбор ответа GigaChat: JSON может прийти в обёртке ``` или с текстом вокруг. */
class LlmAnswerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void parsesJsonInCodeFence() {
        String text = "```json\n{\"answer\": \"Можно дважды.\", \"card_ids\": [\"fed-01\"]}\n```";

        LlmAnswer answer = LlmAnswer.parse(text, objectMapper);

        assertEquals("Можно дважды.", answer.answer());
        assertEquals(List.of("fed-01"), answer.cardIds());
    }

    @Test
    void parsesJsonWithTextBeforeAndAfter() {
        // Так GigaChat ответил на №6 и №8 из eval: сначала пересказ текстом, потом JSON.
        String text = "Место предоставляют нуждающимся студентам. "
                + "{\"answer\": \"Место предоставляют нуждающимся.\", \"card_ids\": [\"fed-19\"]}"
                + "\nНадеюсь, это поможет.";

        LlmAnswer answer = LlmAnswer.parse(text, objectMapper);

        assertEquals("Место предоставляют нуждающимся.", answer.answer());
        assertEquals(List.of("fed-19"), answer.cardIds());
    }

    @Test
    void bareNotFoundIsNotFound() {
        // Так GigaChat ответил на №16 из eval.
        assertTrue(LlmAnswer.parse("NOT_FOUND\n", objectMapper).isNotFound());
    }

    @Test
    void returnsNullWhenNoJson() {
        assertNull(LlmAnswer.parse("Академическая задолженность — это неуд или неявка.", objectMapper));
    }
}
