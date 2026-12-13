package com.kettik.telegram;

import com.fasterxml.jackson.databind.JsonNode;
import com.kettik.telegram.TelegramLoginService.ContactResult;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Бот Kettik. Работает через «долгий опрос» (getUpdates): сам ходит в Telegram за новыми сообщениями,
 * поэтому не нужен ни публичный адрес, ни webhook — бот работает даже на ноутбуке.
 *
 * Что умеет:
 *  - «/start токен» (пришёл с сайта) — просит поделиться номером кнопкой;
 *  - контакт — подтверждает вход на сайте;
 *  - просто «/start» — объясняет, как войти.
 */
@Component
public class TelegramBot {

    private static final Logger log = LoggerFactory.getLogger(TelegramBot.class);
    private static final int POLL_TIMEOUT_SECONDS = 25;

    static final String ASK_CONTACT = "Чтобы войти на сайт Kettik, нажмите кнопку «📱 Поделиться номером» внизу. "
            + "Мы увидим только ваш номер телефона и имя.";
    static final String DONE = "Готово, вы вошли! Вернитесь во вкладку с сайтом Kettik — страница обновится сама.\n\n"
            + "Сюда будут приходить уведомления о ваших бронях.";
    static final String HELLO = "Здравствуйте! Это бот Kettik Tours.\n"
            + "Чтобы войти, откройте сайт и нажмите «Войти через Telegram» — вы вернётесь сюда по ссылке.";
    static final String EXPIRED = "Ссылка для входа устарела. Вернитесь на сайт и нажмите «Войти через Telegram» ещё раз.";
    static final String NOT_OWN = "Пожалуйста, отправьте свой номер кнопкой «📱 Поделиться номером», а не контакт из записной книжки.";

    private final TelegramSettings settings;
    private final TelegramBotClient client;
    private final TelegramLoginService loginService;
    private volatile boolean running;
    private Thread worker;

    public TelegramBot(TelegramSettings settings, TelegramBotClient client, TelegramLoginService loginService) {
        this.settings = settings;
        this.client = client;
        this.loginService = loginService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void startPolling() {
        if (!settings.botEnabled()) return;
        running = true;
        worker = new Thread(this::pollLoop, "telegram-bot");
        worker.setDaemon(true);
        worker.start();
        log.info("Telegram-бот @{} запущен", settings.username());
    }

    @PreDestroy
    public void stop() {
        running = false;
        if (worker != null) worker.interrupt();
    }

    private void pollLoop() {
        long offset = 0;
        while (running) {
            try {
                JsonNode updates = client.getUpdates(offset, POLL_TIMEOUT_SECONDS);
                for (JsonNode update : updates) {
                    offset = update.path("update_id").asLong() + 1;
                    try {
                        handle(update.path("message"));
                    } catch (Exception e) {
                        log.warn("Не удалось обработать сообщение бота: {}", e.getMessage());
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.warn("Telegram недоступен ({}), повторим через 5 секунд", e.getMessage());
                sleep(5000);
            }
        }
    }

    /** Обработать одно сообщение. Отдельный метод — чтобы проверить логику без настоящего Telegram. */
    void handle(JsonNode message) throws Exception {
        if (message.isMissingNode() || !"private".equals(message.path("chat").path("type").asText())) {
            return; // в группах бот не работает
        }
        long chatId = message.path("chat").path("id").asLong();
        long fromId = message.path("from").path("id").asLong();

        JsonNode contact = message.path("contact");
        if (!contact.isMissingNode()) {
            Long contactUserId = contact.hasNonNull("user_id") ? contact.path("user_id").asLong() : null;
            ContactResult result = loginService.onContact(chatId, fromId, contactUserId,
                    contact.path("phone_number").asText(null),
                    message.path("from").path("first_name").asText(null),
                    message.path("from").path("username").asText(null));
            switch (result) {
                case OK -> client.sendMessage(chatId, DONE, Map.of("remove_keyboard", true));
                case NOT_OWN_CONTACT -> client.sendMessage(chatId, NOT_OWN, contactKeyboard());
                case EXPIRED, NO_LOGIN -> client.sendMessage(chatId, EXPIRED, Map.of("remove_keyboard", true));
            }
            return;
        }

        String text = message.path("text").asText("");
        if (text.startsWith("/start")) {
            String token = text.length() > 7 ? text.substring(7).trim() : "";
            if (token.isEmpty()) {
                client.sendMessage(chatId, HELLO, null);
            } else if (loginService.onStart(chatId, token)) {
                client.sendMessage(chatId, ASK_CONTACT, contactKeyboard());
            } else {
                client.sendMessage(chatId, EXPIRED, null);
            }
        } else {
            client.sendMessage(chatId, HELLO, null);
        }
    }

    /** Кнопка под полем ввода: Telegram сам отправит настоящий номер пользователя. */
    static Map<String, Object> contactKeyboard() {
        return Map.of(
                "keyboard", List.of(List.of(Map.of("text", "📱 Поделиться номером", "request_contact", true))),
                "resize_keyboard", true,
                "one_time_keyboard", true);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
