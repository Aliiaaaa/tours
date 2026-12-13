package com.kettik.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;

/**
 * Вход через Google включается, только если заданы ключи из Google Cloud Console
 * (переменные окружения GOOGLE_CLIENT_ID и GOOGLE_CLIENT_SECRET). Без них сайт работает, просто кнопки Google нет.
 */
@Configuration
@ConditionalOnExpression("!'${kettik.google.client-id:}'.isBlank()")
public class GoogleAuthConfig {

    @Bean
    public ClientRegistrationRepository clientRegistrationRepository(
            @Value("${kettik.google.client-id}") String clientId,
            @Value("${kettik.google.client-secret:}") String clientSecret) {
        if (clientSecret.isBlank()) {
            throw new IllegalStateException("Задан GOOGLE_CLIENT_ID, но не задан GOOGLE_CLIENT_SECRET");
        }
        return new InMemoryClientRegistrationRepository(
                CommonOAuth2Provider.GOOGLE.getBuilder("google")
                        .clientId(clientId)
                        .clientSecret(clientSecret)
                        .scope("openid", "profile", "email") // только имя и почта — больше нам не нужно
                        .build());
    }
}
