package com.kettik.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/** История переписки. Последнее сообщение — вопрос клиента. */
public record AssistantRequest(
        @NotEmpty(message = "Напишите вопрос")
        @Size(max = 20, message = "Слишком длинная переписка — начните новый чат")
        List<@Valid ChatMessage> messages
) {
}
