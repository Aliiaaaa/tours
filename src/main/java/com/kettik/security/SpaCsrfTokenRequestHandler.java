package com.kettik.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.util.StringUtils;

import java.util.function.Supplier;

/**
 * Защита от CSRF для одностраничного сайта (React) — по рекомендации документации Spring Security.
 *
 * Сервер кладёт токен в cookie XSRF-TOKEN, JavaScript читает его и отправляет обратно
 * в заголовке X-XSRF-TOKEN. Чужой сайт прочитать нашу cookie не может, поэтому подделать запрос не сможет.
 */
public final class SpaCsrfTokenRequestHandler implements CsrfTokenRequestHandler {

    private final CsrfTokenRequestHandler plain = new CsrfTokenRequestAttributeHandler();
    private final CsrfTokenRequestHandler xor = new XorCsrfTokenRequestAttributeHandler();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> csrfToken) {
        // XOR-защита от атаки BREACH для токена, который попадает в ответ
        this.xor.handle(request, response, csrfToken);
        // Сразу создаём токен, чтобы cookie XSRF-TOKEN появилась уже после первого запроса
        csrfToken.get();
    }

    @Override
    public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
        String headerValue = request.getHeader(csrfToken.getHeaderName());
        // Из заголовка (React) приходит «сырой» токен из cookie, из формы — XOR-закодированный
        return (StringUtils.hasText(headerValue) ? this.plain : this.xor).resolveCsrfTokenValue(request, csrfToken);
    }
}
