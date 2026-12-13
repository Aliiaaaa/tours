package com.kettik.dto;

/** Какие способы входа включены — чтобы сайт показал нужные кнопки. */
public record AuthProvidersResponse(
        boolean telegram,
        String telegramBot,
        boolean telegramDevMode,
        boolean google
) {
}
