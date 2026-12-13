package com.kettik.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

/**
 * «Вошёл клиент №id». Хранится в сессии, как вход менеджера, но роль другая — CUSTOMER,
 * поэтому в кабинет менеджера и админку с ней не попасть.
 */
public class CustomerAuthentication extends AbstractAuthenticationToken {

    public static final String ROLE = "ROLE_CUSTOMER";

    private final Long customerId;

    public CustomerAuthentication(Long customerId) {
        super(List.of(new SimpleGrantedAuthority(ROLE)));
        this.customerId = customerId;
        setAuthenticated(true);
    }

    public Long getCustomerId() {
        return customerId;
    }

    @Override
    public Object getCredentials() {
        return null; // пароля нет
    }

    @Override
    public Object getPrincipal() {
        return customerId;
    }

    @Override
    public String getName() {
        return "customer:" + customerId;
    }
}
