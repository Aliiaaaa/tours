package com.kettik.controller;

import com.kettik.dto.AuthProvidersResponse;
import com.kettik.dto.AccountResponse;
import com.kettik.dto.DevTelegramConfirmRequest;
import com.kettik.dto.RegisterRequest;
import com.kettik.exception.BookingException;
import com.kettik.service.StaffService;
import com.kettik.dto.TelegramStartResponse;
import com.kettik.dto.TelegramStatusResponse;
import com.kettik.entity.Customer;
import com.kettik.exception.NotFoundException;
import com.kettik.security.CustomerAuthentication;
import com.kettik.security.GoogleLoginSuccessHandler;
import com.kettik.security.SessionSignIn;
import com.kettik.service.CustomerService;
import com.kettik.telegram.TelegramLoginService;
import com.kettik.telegram.TelegramLoginService.PollResult;
import com.kettik.telegram.TelegramLoginService.PollStatus;
import com.kettik.telegram.TelegramSettings;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Вход клиентов.
 *  GET  /api/auth/customer/providers         — какие способы входа включены;
 *  POST /api/auth/customer/register          — регистрация по почте (ФИО, WhatsApp, почта, пароль) и сразу вход;
 *  POST /api/auth/customer/telegram/start    — начать вход через Telegram (получить ссылку на бота);
 *  GET  /api/auth/customer/telegram/status   — сайт спрашивает, подтвердил ли человек вход в боте;
 *  POST /api/auth/customer/telegram/dev-confirm — только режим разработки (бот не настроен);
 *  GET  /api/auth/customer/google/link       — привязать Google к уже открытому аккаунту.
 * Сам вход через Google — стандартный Spring Security: /oauth2/authorization/google (см. SecurityConfig).
 */
@RestController
@RequestMapping("/api/auth/customer")
public class CustomerAuthController {

    /** Токены входа, начатые в этой сессии браузера: чужой токен из другого браузера не подойдёт. */
    static final String TOKENS_ATTR = "kettik.telegramTokens";
    private static final int MAX_TOKENS_PER_SESSION = 5;

    private final TelegramSettings telegram;
    private final TelegramLoginService loginService;
    private final CustomerService customerService;
    private final SessionSignIn sessionSignIn;
    private final ObjectProvider<ClientRegistrationRepository> googleClients;
    private final ObjectProvider<StaffService> staffService;

    public CustomerAuthController(TelegramSettings telegram, TelegramLoginService loginService,
                                  CustomerService customerService, SessionSignIn sessionSignIn,
                                  ObjectProvider<ClientRegistrationRepository> googleClients,
                                  ObjectProvider<StaffService> staffService) {
        this.telegram = telegram;
        this.loginService = loginService;
        this.customerService = customerService;
        this.sessionSignIn = sessionSignIn;
        this.googleClients = googleClients;
        this.staffService = staffService;
    }

    /** Регистрация по почте. Почту сотрудника занять нельзя: по ней в окне «Войти» открывается кабинет. */
    @PostMapping("/register")
    public AccountResponse register(@Valid @RequestBody RegisterRequest body,
                                    HttpServletRequest request, HttpServletResponse response) {
        StaffService staff = staffService.getIfAvailable();
        if (staff != null && staff.findByLogin(body.email().trim()).isPresent()) {
            throw new BookingException("Эта почта уже используется – выберите другую");
        }
        Customer customer = customerService.register(body.name(), body.phone(), body.email(), body.password());
        sessionSignIn.signIn(new CustomerAuthentication(customer.getId()), request, response);
        return customerService.account(customer.getId());
    }

    @GetMapping("/providers")
    public AuthProvidersResponse providers() {
        return new AuthProvidersResponse(
                telegram.botEnabled() || telegram.devLogin(),
                telegram.botEnabled() ? telegram.username() : null,
                telegram.devLogin(),
                googleClients.getIfAvailable() != null);
    }

    @PostMapping("/telegram/start")
    public TelegramStartResponse startTelegram(HttpSession session) {
        if (!telegram.botEnabled() && !telegram.devLogin()) {
            throw new NotFoundException("Вход через Telegram не настроен");
        }
        String token = loginService.start();
        Set<String> tokens = sessionTokens(session);
        if (tokens.size() >= MAX_TOKENS_PER_SESSION) {
            tokens.remove(tokens.iterator().next()); // самый старый
        }
        tokens.add(token);
        session.setAttribute(TOKENS_ATTR, tokens);
        return new TelegramStartResponse(token, telegram.botEnabled() ? telegram.botLink(token) : null, telegram.devLogin());
    }

    /**
     * Сайт спрашивает раз в 2 секунды. Когда человек поделился номером в боте — входим
     * (или привязываем Telegram к уже открытому аккаунту) и отдаём профиль.
     */
    @GetMapping("/telegram/status")
    public TelegramStatusResponse telegramStatus(@RequestParam String token, Authentication authentication,
                                                 HttpServletRequest request, HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session == null || !sessionTokens(session).contains(token)) {
            return new TelegramStatusResponse(PollStatus.EXPIRED.name(), false, null);
        }
        PollResult result = loginService.poll(token);
        if (result.status() != PollStatus.CONFIRMED) {
            if (result.status() == PollStatus.EXPIRED) forgetToken(session, token);
            return new TelegramStatusResponse(result.status().name(), result.botOpened(), null);
        }
        forgetToken(session, token);
        Long current = SessionSignIn.customerId(authentication);
        Customer customer = current != null
                ? customerService.linkTelegram(current, result.contact())
                : customerService.loginWithTelegram(result.contact());
        sessionSignIn.signIn(new CustomerAuthentication(customer.getId()), request, response);
        return new TelegramStatusResponse(PollStatus.CONFIRMED.name(), true, customerService.account(customer.getId()));
    }

    @PostMapping("/telegram/dev-confirm")
    public void devConfirm(@Valid @RequestBody DevTelegramConfirmRequest body, HttpServletRequest request) {
        if (!telegram.devLogin()) {
            throw new NotFoundException("Режим разработки выключен");
        }
        HttpSession session = request.getSession(false);
        if (session == null || !sessionTokens(session).contains(body.token())
                || !loginService.devConfirm(body.token(), body.phone(), body.name())) {
            throw new IllegalArgumentException("Ссылка для входа устарела — начните вход заново");
        }
    }

    /** Привязать Google: запоминаем, к какому аккаунту, и отправляем на стандартный вход Google. */
    @GetMapping("/google/link")
    public void linkGoogle(Authentication authentication, HttpServletRequest request,
                           HttpServletResponse response) throws IOException {
        if (googleClients.getIfAvailable() == null) {
            throw new NotFoundException("Вход через Google не настроен");
        }
        Long customerId = SessionSignIn.customerId(authentication);
        request.getSession().setAttribute(GoogleLoginSuccessHandler.LINK_ATTR, customerId);
        response.sendRedirect("/oauth2/authorization/google");
    }

    @SuppressWarnings("unchecked")
    private static Set<String> sessionTokens(HttpSession session) {
        Object value = session.getAttribute(TOKENS_ATTR);
        return value instanceof Set<?> set ? (Set<String>) set : new LinkedHashSet<>();
    }

    private static void forgetToken(HttpSession session, String token) {
        Set<String> tokens = sessionTokens(session);
        tokens.remove(token);
        session.setAttribute(TOKENS_ATTR, tokens);
    }
}
