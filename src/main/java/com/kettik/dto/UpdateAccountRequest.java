package com.kettik.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Клиент меняет имя, телефон (если он не подтверждён через Telegram) и уведомления. null — не менять. */
public record UpdateAccountRequest(
        @Size(max = 100, message = "Имя слишком длинное")
        String name,

        @Pattern(regexp = "^\\+?[0-9 ()-]{9,20}$", message = "Телефон в формате +996 555 123 456")
        String phone,

        Boolean notificationsEnabled
) {
}
