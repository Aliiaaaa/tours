package com.kettik.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Одно сообщение в чате с помощником: от клиента (user) или от помощника (assistant). */
public record ChatMessage(
        @NotBlank
        @Pattern(regexp = "user|assistant", message = "role должен быть user или assistant")
        String role,

        @NotBlank(message = "Пустое сообщение")
        @Size(max = 1000, message = "Сообщение слишком длинное (максимум 1000 символов)")
        String content
) {
}
