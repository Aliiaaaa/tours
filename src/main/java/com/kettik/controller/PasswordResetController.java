package com.kettik.controller;

import com.kettik.dto.ForgotPasswordRequest;
import com.kettik.dto.ResetPasswordRequest;
import com.kettik.service.PasswordResetService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * «Забыли пароль?» для клиентов.
 *  POST /api/auth/customer/password/forgot – {"email"}: отправить письмо со ссылкой (ответ 204 всегда, даже если почты нет);
 *  POST /api/auth/customer/password/reset  – {"token", "newPassword"}: задать новый пароль.
 */
@RestController
@RequestMapping("/api/auth/customer/password")
public class PasswordResetController {

    private final PasswordResetService passwordResetService;

    public PasswordResetController(PasswordResetService passwordResetService) {
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/forgot")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void forgot(@Valid @RequestBody ForgotPasswordRequest body) {
        passwordResetService.requestReset(body.email());
    }

    @PostMapping("/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@Valid @RequestBody ResetPasswordRequest body) {
        passwordResetService.resetPassword(body.token(), body.newPassword());
    }
}
