package com.kettik.dto;

/**
 * Ответ на вход по почте. Одна форма для всех: сайт сам понимает, кто вошёл.
 * kind = STAFF – сотрудник (user заполнен, сайт открывает кабинет),
 * kind = CUSTOMER – клиент (account заполнен, остаётся на сайте).
 */
public record EmailLoginResponse(String kind, CurrentUserResponse user, AccountResponse account) {

    public static EmailLoginResponse staff(CurrentUserResponse user) {
        return new EmailLoginResponse("STAFF", user, null);
    }

    public static EmailLoginResponse customer(AccountResponse account) {
        return new EmailLoginResponse("CUSTOMER", null, account);
    }
}
