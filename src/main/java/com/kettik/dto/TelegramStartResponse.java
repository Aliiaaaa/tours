package com.kettik.dto;

/** Одноразовый токен входа и ссылка на бота (null в режиме разработки). */
public record TelegramStartResponse(String token, String botUrl, boolean devMode) {
}
