package com.kettik.dto;

import java.time.Instant;
import java.util.Map;

/** Единый формат ошибки, чтобы фронтенду было проще показывать сообщения. */
public record ErrorResponse(
        int status,
        String error,
        String message,
        Map<String, String> fieldErrors,
        Instant timestamp
) {
    public static ErrorResponse of(int status, String error, String message) {
        return new ErrorResponse(status, error, message, Map.of(), Instant.now());
    }
}
