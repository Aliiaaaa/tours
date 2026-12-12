package com.kettik.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kettik.dto.ChatMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Клиент Claude API (Anthropic Messages API).
 * Обычный HTTP-запрос через встроенный в Java HttpClient — без дополнительных библиотек.
 */
@Component
public class ClaudeClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(ClaudeClient.class);
    private static final URI API_URL = URI.create("https://api.anthropic.com/v1/messages");
    private static final String API_VERSION = "2023-06-01";
    private static final int MAX_TOKENS = 700;

    private final String apiKey;
    private final String model;
    private final Duration timeout;
    private final ObjectMapper objectMapper;
    private final HttpClient http;

    public ClaudeClient(@Value("${kettik.ai.api-key:}") String apiKey,
                        @Value("${kettik.ai.model:claude-haiku-5-5}") String model,
                        @Value("${kettik.ai.timeout-seconds:30}") int timeoutSeconds,
                        ObjectMapper objectMapper) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        this.timeout = Duration.ofSeconds(timeoutSeconds);
        this.objectMapper = objectMapper;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    @Override
    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    @Override
    public String complete(String systemPrompt, List<ChatMessage> messages) {
        if (!isConfigured()) {
            throw new LlmException("API-ключ не задан");
        }
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", model);
            body.put("max_tokens", MAX_TOKENS);
            body.put("system", systemPrompt);
            body.put("messages", messages.stream()
                    .map(m -> Map.of("role", m.role(), "content", m.content()))
                    .toList());

            HttpRequest request = HttpRequest.newBuilder(API_URL)
                    .timeout(timeout)
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", API_VERSION)
                    .header("content-type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();

            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                // Текст ошибки пишем только в лог: клиенту сайта он ни к чему
                log.warn("Claude API ответил {}: {}", response.statusCode(), response.body());
                throw new LlmException("Claude API ответил кодом " + response.statusCode());
            }
            return extractText(objectMapper.readTree(response.body()));
        } catch (IOException e) {
            throw new LlmException("Не удалось связаться с Claude API", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("Запрос к Claude API прерван", e);
        }
    }

    /** В ответе массив content: берём все текстовые блоки и склеиваем. */
    private String extractText(JsonNode root) {
        StringBuilder text = new StringBuilder();
        for (JsonNode block : root.path("content")) {
            if ("text".equals(block.path("type").asText())) {
                text.append(block.path("text").asText());
            }
        }
        if (text.isEmpty()) {
            throw new LlmException("Claude API вернул пустой ответ");
        }
        return text.toString();
    }
}
