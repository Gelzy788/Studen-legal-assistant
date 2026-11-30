package ru.mai.pravilo.llm;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * Один HTTP-клиент для GigaChat (и токен, и ответы) с таймаутом llm.timeout.
 * SSL проверяется стандартно — по хранилищу JRE, куда Dockerfile импортирует сертификат Минцифры.
 */
@Configuration
public class LlmHttpConfig {

    @Bean
    public RestClient gigaChatRestClient(RestClient.Builder builder, @Value("${llm.timeout}") Duration timeout) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);
        return builder.requestFactory(requestFactory).build();
    }
}
