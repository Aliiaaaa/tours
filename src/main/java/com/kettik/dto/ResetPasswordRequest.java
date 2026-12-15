package com.kettik.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Новый пароль по коду из письма. */
public record ResetPasswordRequest(
        @NotBlank(message = "Нет кода из письма")
        @Size(max = 100)
        String token,

        @NotBlank(message = "Придумайте пароль")
        @Size(min = 8, max = 100, message = "Пароль – от 8 символов")
        String newPassword
) {
}
