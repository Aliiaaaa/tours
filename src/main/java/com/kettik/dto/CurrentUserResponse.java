package com.kettik.dto;

import java.util.List;

/** Кто сейчас вошёл: логин и роли. Пароль, конечно, не отдаём. */
public record CurrentUserResponse(String username, List<String> roles) {
}
