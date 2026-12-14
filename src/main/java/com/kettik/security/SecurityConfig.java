package com.kettik.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kettik.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpMethod;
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
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

import java.io.IOException;

/**
 * Настройки безопасности.
 *
 *  - /api/admin/** — только для администратора (роль ADMIN): туры, даты, фото;
 *  - /api/manager/** — для менеджера (роль MANAGER): заявки и выезды. У админа есть обе роли;
 *  - POST /api/bookings и /api/account/** — только для вошедшего клиента (роль CUSTOMER, вход через Telegram или Google);
 *  - всё остальное (каталог, расписание, помощник, страницы сайта) — открыто для всех;
 *  - вход через POST /api/auth/login, выход — POST /api/auth/logout, вход хранится в сессии;
 *  - CSRF-защита включена для всех изменяющих запросов (POST, PATCH, DELETE);
 *  - ошибки доступа отдаём JSON-ом: 401 — не вошли, 403 — нет прав или нет CSRF-токена.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);
    private static final String DEV_PASSWORD = "manager123";
    private static final String DEV_ADMIN_PASSWORD = "admin123";

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper objectMapper,
                                                   ObjectProvider<ClientRegistrationRepository> googleClients,
                                                   ObjectProvider<GoogleLoginSuccessHandler> googleSuccess) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        // Отменить выезд может только админ; менеджер видит метку «Нужно решение», но решает админ
                        .requestMatchers(HttpMethod.POST, "/api/manager/trips/*/cancel").hasRole("ADMIN")
                        .requestMatchers("/api/manager/**").hasRole("MANAGER")
                        // Покупка и профиль — только после входа клиента (Telegram или Google)
                        .requestMatchers(HttpMethod.POST, "/api/bookings").hasRole("CUSTOMER")
                        .requestMatchers("/api/account/**", "/api/auth/customer/google/link").hasRole("CUSTOMER")
                        .anyRequest().permitAll())
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler()))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, e) ->
                                writeError(response, objectMapper, HttpStatus.UNAUTHORIZED,
                                        request.getRequestURI().startsWith("/api/manager") || request.getRequestURI().startsWith("/api/admin")
                                                ? "Войдите в кабинет менеджера"
                                                : "Войдите через Telegram или Google, чтобы продолжить"))
                        .accessDeniedHandler((request, response, e) ->
                                writeError(response, objectMapper, HttpStatus.FORBIDDEN, "Доступ запрещён. Обновите страницу и попробуйте ещё раз")))
                .logout(logout -> logout
                        .logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler((request, response, auth) -> response.setStatus(HttpStatus.NO_CONTENT.value())))
                // Стандартные страница входа и всплывающее окно браузера нам не нужны — вход делает React
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable());

        // Вход через Google — только если заданы ключи (см. GoogleAuthConfig)
        if (googleClients.getIfAvailable() != null) {
            http.oauth2Login(oauth -> oauth
                    .loginPage("/profile") // своя страница входа, стандартная Spring не нужна
                    .successHandler(googleSuccess.getObject())
                    .failureHandler((request, response, e) -> response.sendRedirect("/login/done?error=google")));
        }
        return http.build();
    }

    /** Пароли храним только в виде хэша BCrypt. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Две учётные записи из настроек: менеджер (заявки и выезды) и админ (ещё и туры).
     * Позже пользователей можно перенести в базу.
     */
    @Bean
    public UserDetailsService userDetailsService(@Value("${kettik.manager.username:manager}") String username,
                                                 @Value("${kettik.manager.password:" + DEV_PASSWORD + "}") String password,
                                                 @Value("${kettik.admin.username:admin}") String adminUsername,
                                                 @Value("${kettik.admin.password:" + DEV_ADMIN_PASSWORD + "}") String adminPassword,
                                                 PasswordEncoder passwordEncoder) {
        if (DEV_PASSWORD.equals(password)) {
            log.warn("Пароль менеджера по умолчанию! Задайте свой в переменной окружения KETTIK_MANAGER_PASSWORD");
        }
        if (DEV_ADMIN_PASSWORD.equals(adminPassword)) {
            log.warn("Пароль администратора по умолчанию! Задайте свой в переменной окружения KETTIK_ADMIN_PASSWORD");
        }
        if (username.equalsIgnoreCase(adminUsername)) {
            throw new IllegalStateException("Логины менеджера и администратора должны различаться");
        }
        return new InMemoryUserDetailsManager(
                User.withUsername(username)
                        .password(passwordEncoder.encode(password))
                        .roles("MANAGER")
                        .build(),
                User.withUsername(adminUsername)
                        .password(passwordEncoder.encode(adminPassword))
                        .roles("ADMIN", "MANAGER")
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
