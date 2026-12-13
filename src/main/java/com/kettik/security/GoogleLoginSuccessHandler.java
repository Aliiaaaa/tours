package com.kettik.security;

import com.kettik.entity.Customer;
import com.kettik.exception.BookingException;
import com.kettik.service.CustomerService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Google подтвердил вход. Превращаем его в наш обычный вход клиента (CustomerAuthentication)
 * и возвращаем человека на сайт: /login/done (React сам вернёт его туда, откуда он начал вход).
 */
@Component
public class GoogleLoginSuccessHandler implements AuthenticationSuccessHandler {

    /** Если в сессии лежит id клиента — значит, он привязывает Google к своему аккаунту, а не входит. */
    public static final String LINK_ATTR = "kettik.googleLinkCustomerId";

    private final CustomerService customerService;
    private final SessionSignIn sessionSignIn;

    public GoogleLoginSuccessHandler(CustomerService customerService, SessionSignIn sessionSignIn) {
        this.customerService = customerService;
        this.sessionSignIn = sessionSignIn;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        OAuth2User user = (OAuth2User) authentication.getPrincipal();
        String sub = user.getAttribute("sub");
        String name = user.getAttribute("name");
        // Почту берём, только если Google её подтвердил
        String email = Boolean.TRUE.equals(user.getAttribute("email_verified")) ? user.getAttribute("email") : null;

        HttpSession session = request.getSession();
        Long linkTo = (Long) session.getAttribute(LINK_ATTR);
        session.removeAttribute(LINK_ATTR);

        try {
            Customer customer = linkTo != null
                    ? customerService.linkGoogle(linkTo, sub, email)
                    : customerService.loginWithGoogle(sub, email, name);
            sessionSignIn.signIn(new CustomerAuthentication(customer.getId()), request, response);
            response.sendRedirect(linkTo != null ? "/login/done?linked=google" : "/login/done");
        } catch (BookingException e) {
            if (linkTo != null) {
                // привязать не вышло — остаёмся в своём аккаунте
                sessionSignIn.signIn(new CustomerAuthentication(linkTo), request, response);
            } else {
                new SecurityContextLogoutHandler().logout(request, response, authentication);
            }
            response.sendRedirect("/login/done?error=" + URLEncoder.encode(e.getMessage(), StandardCharsets.UTF_8));
        }
    }
}
