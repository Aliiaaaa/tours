package com.kettik.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Только для режима разработки: подтвердить вход без настоящего бота. */
public record DevTelegramConfirmRequest(
        @NotBlank String token,

        @NotBlank(message = "Укажите телефон")
        @Pattern(regexp = "^\\+?[0-9 ()-]{9,20}$", message = "Телефон в формате +996 555 123 456")
        String phone,

        @Size(max = 100) String name
) {
}
