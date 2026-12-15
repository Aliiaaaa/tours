package com.kettik.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Новый пароль: временный от админа или свой при смене. */
public record PasswordRequest(
        @NotBlank(message = "Введите пароль")
        @Size(min = 8, max = 100, message = "Пароль – от 8 символов")
        String password
) {
}
