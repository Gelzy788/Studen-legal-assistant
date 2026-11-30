package ru.mai.pravilo.llm;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Токен доступа GigaChat. Ключ (LLM_API_KEY) меняется на токен, который живёт ~30 минут.
 * Токен храним в памяти и берём новый за минуту до истечения — а не на каждый вопрос.
 * Ни ключ, ни токен не пишем в лог.
 */
@Service
public class GigaChatTokenService {

    private static final Logger log = LoggerFactory.getLogger(GigaChatTokenService.class);
    private static final Duration REFRESH_BEFORE_EXPIRY = Duration.ofMinutes(1);

    private final RestClient restClient;
    private final String authUrl;
    private final String apiKey;
    private final String scope;

    private String token;
    private Instant expiresAt;

    public GigaChatTokenService(
            RestClient gigaChatRestClient,
            @Value("${llm.auth-url}") String authUrl,
            @Value("${llm.api-key}") String apiKey,
            @Value("${llm.scope}") String scope
    ) {
        this.restClient = gigaChatRestClient;
        this.authUrl = authUrl;
        this.apiKey = apiKey;
        this.scope = scope;
    }

    /** Действующий токен: из памяти или новый, если до истечения меньше минуты. */
    public synchronized String getToken() {
        if (token == null || Instant.now().isAfter(expiresAt.minus(REFRESH_BEFORE_EXPIRY))) {
            requestNewToken();
        }
        return token;
    }

    /** Забыть токен (например, GigaChat ответил 401) — следующий getToken() получит новый. */
    public synchronized void reset() {
        token = null;
        expiresAt = null;
    }

    private void requestNewToken() {
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("LLM_API_KEY не задан — GigaChat недоступен");
            throw new LlmUnavailableException("Не задан ключ GigaChat");
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("scope", scope);

        TokenResponse response;
        try {
            response = restClient.post()
                    .uri(authUrl)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON)
                    .header("RqUID", UUID.randomUUID().toString())
                    .header(HttpHeaders.AUTHORIZATION, "Basic " + apiKey)
                    .body(form)
                    .retrieve()
                    .body(TokenResponse.class);
        } catch (HttpClientErrorException.Unauthorized e) {
            log.warn("GigaChat отклонил ключ при получении токена (401): проверьте LLM_API_KEY и LLM_SCOPE");
            throw new LlmUnavailableException("Ключ GigaChat отклонён");
        } catch (RestClientException e) {
            log.warn("Не удалось получить токен GigaChat: {}", e.getClass().getSimpleName());
            throw new LlmUnavailableException("Не удалось получить токен GigaChat");
        }

        if (response == null || response.accessToken() == null) {
            throw new LlmUnavailableException("GigaChat не вернул токен");
        }
        token = response.accessToken();
        // expires_at приходит в миллисекундах с 1970 года, а не в секундах.
        expiresAt = Instant.ofEpochMilli(response.expiresAt());
        log.info("Получен новый токен GigaChat, действует до {}", expiresAt);
    }

    record TokenResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("expires_at") long expiresAt
    ) {
    }
}
