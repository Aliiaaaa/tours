package com.kettik.dto;

import java.util.List;

/** Аккаунт клиента для профиля. Чат-id Telegram и Google-id наружу не отдаём — только «привязан или нет». */
public record AccountResponse(
        Long id,
        String name,
        String phone,
        boolean phoneVerified,
        String email,
        boolean telegramLinked,
        String telegramUsername,
        boolean googleLinked,
        boolean notificationsEnabled,
        List<Long> favorites,
        /** Есть ли пароль для входа по почте */
        boolean passwordLogin,
        /** Указаны ли ФИО (фамилия и имя) и номер WhatsApp. Нет – сайт попросит дополнить профиль. */
        boolean profileComplete
) {
}
