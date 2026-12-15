package com.kettik.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Вход в кабинет: почта сотрудника (или встроенный логин, например admin) и пароль. */
public record LoginRequest(
        @NotBlank(message = "Введите почту")
        @Size(max = 100)
        String username,

        @NotBlank(message = "Введите пароль")
        @Size(max = 200)
        String password
) {
}
