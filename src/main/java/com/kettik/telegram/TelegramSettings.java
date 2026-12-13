package com.kettik.telegram;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Настройки бота. Токен — пароль бота, поэтому только в переменной окружения KETTIK_TELEGRAM_BOT_TOKEN.
 * Нет токена — бот выключен, и (если не запрещено) работает «режим разработки»: вход подтверждается кнопкой на сайте.
 */
@Component
public class TelegramSettings {

    private static final Logger log = LoggerFactory.getLogger(TelegramSettings.class);

    private final String token;
    private final String username;
    private final boolean devLoginAllowed;

    public TelegramSettings(@Value("${kettik.telegram.bot-token:}") String token,
                            @Value("${kettik.telegram.bot-username:}") String username,
                            @Value("${kettik.auth.dev-login:true}") boolean devLoginAllowed) {
        this.token = token == null ? "" : token.trim();
        this.username = username == null ? "" : username.trim().replaceFirst("^@", "");
        this.devLoginAllowed = devLoginAllowed;
        if (botEnabled() && this.username.isEmpty()) {
            throw new IllegalStateException("Задан токен бота, но не задан KETTIK_TELEGRAM_BOT_USERNAME (например, kettik_test_bot)");
        }
        if (!botEnabled()) {
            log.warn(devLogin()
                    ? "Telegram-бот не настроен (нет KETTIK_TELEGRAM_BOT_TOKEN) — вход работает в режиме разработки"
                    : "Telegram-бот не настроен (нет KETTIK_TELEGRAM_BOT_TOKEN) — вход через Telegram выключен");
        }
    }

    public boolean botEnabled() {
        return !token.isEmpty();
    }

    /** Режим разработки: только когда бота нет. С настоящим ботом подделать вход кнопкой нельзя. */
    public boolean devLogin() {
        return !botEnabled() && devLoginAllowed;
    }

    public String token() {
        return token;
    }

    public String username() {
        return username;
    }

    public String botLink(String startToken) {
        return "https://t.me/" + username + "?start=" + startToken;
    }
}
