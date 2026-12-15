package com.kettik.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Сотрудник меняет свой пароль: старый (для проверки) и новый. */
public record ChangePasswordRequest(
        @NotBlank(message = "Введите текущий пароль")
        String currentPassword,

        @NotBlank(message = "Придумайте новый пароль")
        @Size(min = 8, max = 100, message = "Новый пароль – от 8 символов")
        String newPassword
) {
}
