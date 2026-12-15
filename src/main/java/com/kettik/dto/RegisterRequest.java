package com.kettik.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Регистрация клиента по почте. ФИО и номер WhatsApp обязательны. */
public record RegisterRequest(
        @NotBlank(message = "Укажите ФИО")
        @Size(max = 100, message = "ФИО – не длиннее 100 символов")
        String name,

        @NotBlank(message = "Укажите номер WhatsApp")
        @Size(max = 30)
        String phone,

        @NotBlank(message = "Укажите почту")
        @Size(max = 200)
        String email,

        @NotBlank(message = "Придумайте пароль")
        @Size(min = 8, max = 100, message = "Пароль – от 8 символов")
        String password
) {
}
