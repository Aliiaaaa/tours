package com.kettik.controller;

import com.kettik.dto.ChangePasswordRequest;
import com.kettik.dto.CurrentUserResponse;
import com.kettik.dto.EmailLoginResponse;
import com.kettik.entity.Customer;
import com.kettik.security.CustomerAuthentication;
import com.kettik.service.CustomerService;
import org.springframework.security.authentication.DisabledException;
import com.kettik.entity.Staff;
import com.kettik.service.StaffService;
import org.springframework.beans.factory.ObjectProvider;
import com.kettik.dto.ErrorResponse;
import com.kettik.dto.LoginRequest;
import com.kettik.exception.TooManyAttemptsException;
import com.kettik.security.LoginAttemptLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Optional;

/**
 * Вход менеджера.
 * POST /api/auth/login  — проверить логин и пароль, запомнить вход в сессии;
 * POST /api/auth/email-login — общий вход по почте из окна «Войти» на сайте: сотрудник или клиент;
 * GET  /api/auth/me     — кто сейчас вошёл (401, если никто);
 * POST /api/auth/password — сотрудник меняет свой пароль;
 * POST /api/auth/logout — выход (его обрабатывает сам Spring Security, см. SecurityConfig).
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final LoginAttemptLimiter attemptLimiter;
    /** Сотрудники из базы. В тестах веб-слоя сервиса нет – тогда работают только встроенные входы. */
    private final ObjectProvider<StaffService> staffService;
    /** Клиенты с паролем. В тестах веб-слоя сервиса нет – тогда по почте входят только сотрудники. */
    private final ObjectProvider<CustomerService> customerService;
    private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();
    private final SecurityContextRepository contextRepository = new HttpSessionSecurityContextRepository();

    public AuthController(AuthenticationManager authenticationManager, LoginAttemptLimiter attemptLimiter,
                          ObjectProvider<StaffService> staffService, ObjectProvider<CustomerService> customerService) {
        this.authenticationManager = authenticationManager;
        this.attemptLimiter = attemptLimiter;
        this.staffService = staffService;
        this.customerService = customerService;
    }

    @PostMapping("/login")
    public CurrentUserResponse login(@Valid @RequestBody LoginRequest login,
                                     HttpServletRequest request, HttpServletResponse response) {
        if (attemptLimiter.isBlocked(login.username())) {
            throw new TooManyAttemptsException("Слишком много неудачных попыток. Попробуйте через 5 минут");
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(login.username(), login.password()));
        } catch (AuthenticationException e) {
            attemptLimiter.recordFailure(login.username());
            throw e; // GlobalExceptionHandler превратит в 401 «Неверный логин или пароль»
        }
        attemptLimiter.reset(login.username());
        staffService.ifAvailable(staff -> staff.recordLogin(authentication.getName()));
        remember(authentication, request, response);
        return toResponse(authentication);
    }

    /**
     * Окно «Войти» на сайте: одна форма «почта + пароль» для всех.
     * Сначала проверяем сотрудников (админ, менеджеры) – если подошло, сайт откроет кабинет.
     * Иначе ищем клиента с такой почтой и паролем. Ничего не подошло – «Неверный логин или пароль»,
     * без уточнений, чтобы не подсказывать, есть ли такая почта.
     */
    @PostMapping("/email-login")
    public EmailLoginResponse emailLogin(@Valid @RequestBody LoginRequest login,
                                         HttpServletRequest request, HttpServletResponse response) {
        String username = login.username().trim();
        if (attemptLimiter.isBlocked(username)) {
            throw new TooManyAttemptsException("Слишком много неудачных попыток. Попробуйте через 5 минут");
        }
        try {
            Authentication staff = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(username, login.password()));
            attemptLimiter.reset(username);
            staffService.ifAvailable(s -> s.recordLogin(staff.getName()));
            remember(staff, request, response);
            return EmailLoginResponse.staff(toResponse(staff));
        } catch (DisabledException e) {
            throw e; // доступ сотрудника отключён – так и говорим
        } catch (AuthenticationException notStaff) {
            CustomerService customers = customerService.getIfAvailable();
            if (customers != null) {
                try {
                    Customer customer = customers.loginWithPassword(username, login.password());
                    attemptLimiter.reset(username);
                    remember(new CustomerAuthentication(customer.getId()), request, response);
                    return EmailLoginResponse.customer(customers.account(customer.getId()));
                } catch (AuthenticationException ignored) {
                    // не клиент или неверный пароль – ниже общая ошибка
                }
            }
            attemptLimiter.recordFailure(username);
            throw notStaff;
        }
    }

    /** Запомнить вход в сессии – дальше Spring Security узнаёт человека по cookie. */
    private void remember(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        // Защита от фиксации сессии: после входа у сессии новый идентификатор
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }
        SecurityContext context = contextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        contextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ErrorResponse.of(401, HttpStatus.UNAUTHORIZED.getReasonPhrase(), "Вы не вошли"));
        }
        return ResponseEntity.ok(toResponse(authentication));
    }

    /** Сотрудник меняет свой пароль (в том числе временный от админа при первом входе). */
    @PostMapping("/password")
    public CurrentUserResponse changePassword(@Valid @RequestBody ChangePasswordRequest request, Authentication authentication) {
        StaffService staff = staffService.getIfAvailable();
        if (staff == null) {
            throw new IllegalStateException("Смена пароля сейчас недоступна");
        }
        staff.changeOwnPassword(authentication.getName(), request.currentPassword(), request.newPassword());
        return toResponse(authentication);
    }

    private CurrentUserResponse toResponse(Authentication authentication) {
        List<String> roles = authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
        Optional<Staff> staff = Optional.ofNullable(staffService.getIfAvailable())
                .flatMap(service -> service.findByLogin(authentication.getName()));
        return staff
                .map(s -> new CurrentUserResponse(s.getEmail(), roles, s.getName(), true, s.isMustChangePassword()))
                .orElseGet(() -> new CurrentUserResponse(authentication.getName(), roles));
    }
}
