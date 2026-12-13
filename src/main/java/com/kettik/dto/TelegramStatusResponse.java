package com.kettik.dto;

/** WAITING — ждём человека в Telegram, CONFIRMED — вошли (account заполнен), EXPIRED — токен устарел. */
public record TelegramStatusResponse(String status, boolean botOpened, AccountResponse account) {
}
