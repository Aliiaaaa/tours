package com.kettik.controller;

import com.kettik.dto.ChangePasswordRequest;
import com.kettik.dto.CurrentUserResponse;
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
    private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();
    private final SecurityContextRepository contextRepository = new HttpSessionSecurityContextRepository();

    public AuthController(AuthenticationManager authenticationManager, LoginAttemptLimiter attemptLimiter,
                          ObjectProvider<StaffService> staffService) {
        this.authenticationManager = authenticationManager;
        this.attemptLimiter = attemptLimiter;
        this.staffService = staffService;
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

        // Защита от фиксации сессии: после входа у сессии новый идентификатор
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }
        // Запоминаем вход в сессии — дальше Spring Security узнаёт менеджера по cookie
        SecurityContext context = contextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        contextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);

        return toResponse(authentication);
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
