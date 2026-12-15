package com.kettik.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** «Забыли пароль?»: почта, на которую отправить ссылку. */
public record ForgotPasswordRequest(
        @NotBlank(message = "Укажите почту")
        @Size(max = 200)
        String email
) {
}
