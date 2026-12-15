package com.kettik.dto;

import com.kettik.entity.StaffRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Админ добавляет сотрудника: имя, почта (она же логин), роль и временный пароль. */
public record CreateStaffRequest(
        @NotBlank(message = "Укажите имя")
        @Size(max = 100, message = "Имя – до 100 символов")
        String name,

        @NotBlank(message = "Укажите почту")
        @Email(message = "Почта указана с ошибкой")
        @Size(max = 200)
        String email,

        @NotNull(message = "Выберите роль")
        StaffRole role,

        @NotBlank(message = "Задайте временный пароль")
        @Size(min = 8, max = 100, message = "Пароль – от 8 символов")
        String password
) {
}
