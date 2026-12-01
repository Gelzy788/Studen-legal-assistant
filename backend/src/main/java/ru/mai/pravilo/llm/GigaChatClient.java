package ru.mai.pravilo.llm;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.List;

/** Запрос к GigaChat: системный промт + сообщение пользователя → текст ответа модели. */
@Component
public class GigaChatClient {

    private static final Logger log = LoggerFactory.getLogger(GigaChatClient.class);
    private static final double TEMPERATURE = 0.1;

    private final RestClient restClient;
    private final GigaChatTokenService tokenService;
    private final String baseUrl;
    private final String model;

    public GigaChatClient(
            RestClient gigaChatRestClient,
            GigaChatTokenService tokenService,
            @Value("${llm.base-url}") String baseUrl,
            @Value("${llm.model}") String model
    ) {
        this.restClient = gigaChatRestClient;
        this.tokenService = tokenService;
        this.baseUrl = baseUrl;
        this.model = model;
    }

    /**
     * Системный промт + одно или несколько сообщений пользователя (по порядку) →
     * choices[0]: текст и finish_reason. Любая ошибка или таймаут → LlmUnavailableException.
     */
    public LlmReply complete(String systemPrompt, List<String> userMessages) {
        List<Message> messages = new ArrayList<>();
        messages.add(new Message("system", systemPrompt));
        userMessages.forEach(text -> messages.add(new Message("user", text)));
        ChatRequest request = new ChatRequest(model, messages, TEMPERATURE);
        try {
            try {
                return send(request);
            } catch (HttpClientErrorException.Unauthorized e) {
                // Токен мог истечь раньше, чем мы думали: один раз берём новый и повторяем.
                log.info("GigaChat ответил 401, получаем новый токен и повторяем запрос");
                tokenService.reset();
                return send(request);
            }
        } catch (RestClientException e) {
            log.warn("GigaChat недоступен: {}", e.getClass().getSimpleName());
            throw new LlmUnavailableException("GigaChat недоступен");
        }
    }

    private LlmReply send(ChatRequest request) {
        ChatResponse response = restClient.post()
                .uri(baseUrl + "/chat/completions")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.getToken())
                .body(request)
                .retrieve()
                .body(ChatResponse.class);

        if (response == null || response.choices() == null || response.choices().isEmpty()
                || response.choices().get(0).message() == null) {
            throw new LlmUnavailableException("GigaChat вернул пустой ответ");
        }
        Choice choice = response.choices().get(0);
        return new LlmReply(choice.message().content(), choice.finishReason());
    }

    record ChatRequest(String model, List<Message> messages, double temperature) {
    }

    record Message(String role, String content) {
    }

    record ChatResponse(List<Choice> choices) {
    }

    record Choice(Message message, @JsonProperty("finish_reason") String finishReason) {
    }
}
