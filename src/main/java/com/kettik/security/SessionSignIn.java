package com.kettik.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

/** Запомнить вход в сессии (так же, как делает AuthController для менеджера). */
@Component
public class SessionSignIn {

    private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();
    private final SecurityContextRepository contextRepository = new HttpSessionSecurityContextRepository();

    public void signIn(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        // Защита от фиксации сессии: после входа у сессии новый идентификатор
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }
        SecurityContext context = contextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        contextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
    }

    /** id клиента, если сейчас вошёл клиент; иначе null. */
    public static Long customerId(Authentication authentication) {
        return authentication instanceof CustomerAuthentication customer ? customer.getCustomerId() : null;
    }
}
