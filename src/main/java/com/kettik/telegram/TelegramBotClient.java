package com.kettik.telegram;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/** Минимальный клиент Telegram Bot API: получить новые сообщения и отправить ответ. */
@Component
public class TelegramBotClient {

    private static final String API = "https://api.telegram.org/bot";

    private final TelegramSettings settings;
    private final ObjectMapper objectMapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public TelegramBotClient(TelegramSettings settings, ObjectMapper objectMapper) {
        this.settings = settings;
        this.objectMapper = objectMapper;
    }

    /** Долгий опрос: сервер Telegram держит запрос до timeoutSeconds, пока не появятся сообщения. */
    public JsonNode getUpdates(long offset, int timeoutSeconds) throws IOException, InterruptedException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("offset", offset);
        body.put("timeout", timeoutSeconds);
        body.put("allowed_updates", new String[]{"message"});
        return call("getUpdates", body, Duration.ofSeconds(timeoutSeconds + 10));
    }

    public void sendMessage(long chatId, String text, Map<String, Object> replyMarkup) throws IOException, InterruptedException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("chat_id", chatId);
        body.put("text", text);
        if (replyMarkup != null) body.put("reply_markup", replyMarkup);
        call("sendMessage", body, Duration.ofSeconds(15));
    }

    private JsonNode call(String method, Map<String, Object> body, Duration timeout) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(API + settings.token() + "/" + method))
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        JsonNode json = objectMapper.readTree(response.body());
        if (!json.path("ok").asBoolean(false)) {
            // Токен в сообщение об ошибке не попадает — только метод и описание от Telegram
            throw new IOException("Telegram " + method + ": " + json.path("description").asText("ошибка " + response.statusCode()));
        }
        return json.path("result");
    }
}
