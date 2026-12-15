package com.kettik.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Фронтенд на React — это одна страница index.html, а переходы между экранами делает React Router.
 * Если открыть ссылку /tours/5 напрямую или обновить страницу, браузер спросит у сервера /tours/5.
 * Такого файла нет, поэтому отдаём index.html, а React сам покажет нужный экран.
 */
@Controller
public class SpaController {

    @GetMapping({
            "/schedule", "/tours/{id}", "/checkout", "/done",
            "/history", "/favorites", "/profile",
            "/about", "/certs", "/contacts",
            "/manager", "/login/done", "/reset-password"
    })
    public String forwardToReact() {
        return "forward:/index.html";
    }
}
