package com.kettik.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kettik.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

import java.io.IOException;

/**
 * Настройки безопасности.
 *
 *  - /api/manager/** — только для вошедшего менеджера (роль MANAGER);
 *  - всё остальное (каталог, бронь, помощник, страницы сайта) — открыто для всех;
 *  - вход через POST /api/auth/login, выход — POST /api/auth/logout, вход хранится в сессии;
 *  - CSRF-защита включена для всех изменяющих запросов (POST, PATCH, DELETE);
 *  - ошибки доступа отдаём JSON-ом: 401 — не вошли, 403 — нет прав или нет CSRF-токена.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);
    private static final String DEV_PASSWORD = "manager123";

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper objectMapper) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/manager/**").hasRole("MANAGER")
                        .anyRequest().permitAll())
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler()))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, e) ->
                                writeError(response, objectMapper, HttpStatus.UNAUTHORIZED, "Войдите в кабинет менеджера"))
                        .accessDeniedHandler((request, response, e) ->
                                writeError(response, objectMapper, HttpStatus.FORBIDDEN, "Доступ запрещён. Обновите страницу и попробуйте ещё раз")))
                .logout(logout -> logout
                        .logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler((request, response, auth) -> response.setStatus(HttpStatus.NO_CONTENT.value())))
                // Стандартные страница входа и всплывающее окно браузера нам не нужны — вход делает React
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable());
        return http.build();
    }

    /** Пароли храним только в виде хэша BCrypt. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Менеджер из настроек (одна учётная запись). Позже можно перенести пользователей в базу. */
    @Bean
    public UserDetailsService userDetailsService(@Value("${kettik.manager.username:manager}") String username,
                                                 @Value("${kettik.manager.password:" + DEV_PASSWORD + "}") String password,
                                                 PasswordEncoder passwordEncoder) {
        if (DEV_PASSWORD.equals(password)) {
            log.warn("Пароль менеджера по умолчанию! Задайте свой в переменной окружения KETTIK_MANAGER_PASSWORD");
        }
        return new InMemoryUserDetailsManager(User.withUsername(username)
                .password(passwordEncoder.encode(password))
                .roles("MANAGER")
                .build());
    }

    /** Проверяет логин и пароль — используется в AuthController. */
    @Bean
    public AuthenticationManager authenticationManager(UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    private static void writeError(HttpServletResponse response, ObjectMapper objectMapper,
                                   HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), ErrorResponse.of(status.value(), status.getReasonPhrase(), message));
    }
}
