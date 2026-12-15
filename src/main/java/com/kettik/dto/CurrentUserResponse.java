package com.kettik.dto;

import java.util.List;

/**
 * Кто сейчас вошёл в кабинет. Пароль, конечно, не отдаём.
 * name – имя сотрудника (у встроенных входов – логин);
 * staffAccount – это личный аккаунт из базы (такой может сам сменить пароль);
 * mustChangePassword – вошёл по временному паролю от админа, сначала нужно придумать свой.
 */
public record CurrentUserResponse(String username, List<String> roles, String name,
                                  boolean staffAccount, boolean mustChangePassword) {

    public CurrentUserResponse(String username, List<String> roles) {
        this(username, roles, username, false, false);
    }
}
