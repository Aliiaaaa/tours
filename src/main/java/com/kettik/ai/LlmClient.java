package com.kettik.ai;

import com.kettik.dto.ChatMessage;

import java.util.List;

/**
 * Языковая модель. Интерфейс нужен, чтобы в тестах подставлять «поддельную» модель
 * и не ходить в настоящий платный API.
 */
public interface LlmClient {

    /** Настроен ли клиент (есть ли API-ключ). */
    boolean isConfigured();

    /** Отправить системную инструкцию и переписку, получить текст ответа. */
    String complete(String systemPrompt, List<ChatMessage> messages);
}
