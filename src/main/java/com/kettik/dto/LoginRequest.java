package com.kettik.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Логин и пароль менеджера. */
public record LoginRequest(
        @NotBlank(message = "Введите логин")
        @Size(max = 100)
        String username,

        @NotBlank(message = "Введите пароль")
        @Size(max = 200)
        String password
) {
}
