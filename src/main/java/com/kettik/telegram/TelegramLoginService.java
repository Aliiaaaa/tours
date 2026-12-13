package com.kettik.telegram;

import com.kettik.service.CustomerService.TelegramContact;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Вход через Telegram по шагам:
 *  1. сайт просит одноразовый токен (start) и открывает ссылку t.me/бот?start=токен;
 *  2. бот получает «/start токен» (onStart) и просит поделиться номером;
 *  3. человек жмёт «Поделиться номером» — бот получает контакт (onContact). Проверяем, что это его собственный
 *     номер, а не чужой контакт из записной книжки;
 *  4. сайт раз в пару секунд спрашивает (poll) — как только контакт пришёл, вход готов.
 *
 * Токены живут 10 минут и хранятся в памяти: это короткие ожидания, база для них не нужна.
 */
@Component
public class TelegramLoginService {

    static final Duration TTL = Duration.ofMinutes(10);
    private static final int MAX_PENDING = 10_000;

    public enum PollStatus { WAITING, CONFIRMED, EXPIRED }

    public record PollResult(PollStatus status, boolean botOpened, TelegramContact contact) {
    }

    public enum ContactResult { OK, NOT_OWN_CONTACT, NO_LOGIN, EXPIRED }

    private static final class Pending {
        final Instant createdAt;
        volatile boolean botOpened;
        volatile TelegramContact contact;

        Pending(Instant createdAt) {
            this.createdAt = createdAt;
        }
    }

    private final Map<String, Pending> byToken = new ConcurrentHashMap<>();
    private final Map<Long, String> tokenByChat = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    public TelegramLoginService(Clock clock) {
        this.clock = clock;
    }

    /** Новый одноразовый токен (24 случайных байта — угадать невозможно). */
    public String start() {
        cleanup();
        if (byToken.size() >= MAX_PENDING) {
            throw new IllegalStateException("Слишком много попыток входа. Попробуйте через минуту");
        }
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        byToken.put(token, new Pending(clock.instant()));
        return token;
    }

    /** Бот получил «/start токен» из чата chatId. false — токен неизвестен или устарел. */
    public boolean onStart(long chatId, String token) {
        Pending pending = active(token);
        if (pending == null) return false;
        pending.botOpened = true;
        tokenByChat.put(chatId, token);
        return true;
    }

    /**
     * Бот получил контакт. fromUserId — кто прислал, contactUserId — чей это контакт.
     * В личном чате с ботом chatId совпадает с id пользователя.
     */
    public ContactResult onContact(long chatId, long fromUserId, Long contactUserId,
                                   String phone, String firstName, String username) {
        if (contactUserId == null || contactUserId != fromUserId) {
            return ContactResult.NOT_OWN_CONTACT;
        }
        String token = tokenByChat.remove(chatId);
        if (token == null) return ContactResult.NO_LOGIN;
        Pending pending = active(token);
        if (pending == null) return ContactResult.EXPIRED;
        pending.contact = new TelegramContact(chatId, phone, firstName, username);
        return ContactResult.OK;
    }

    /** Сайт спрашивает, готов ли вход. Подтверждённый токен отдаём один раз и сразу удаляем. */
    public PollResult poll(String token) {
        Pending pending = active(token);
        if (pending == null) return new PollResult(PollStatus.EXPIRED, false, null);
        if (pending.contact == null) return new PollResult(PollStatus.WAITING, pending.botOpened, null);
        byToken.remove(token);
        return new PollResult(PollStatus.CONFIRMED, true, pending.contact);
    }

    /**
     * Режим разработки (бот не настроен): подтверждаем вход номером, введённым на сайте.
     * id чата делаем отрицательным из цифр номера — у настоящих личных чатов id положительные, они не пересекутся.
     */
    public boolean devConfirm(String token, String phone, String name) {
        Pending pending = active(token);
        if (pending == null) return false;
        String digits = phone == null ? "" : phone.replaceAll("\\D", "");
        if (digits.length() < 9 || digits.length() > 15) {
            throw new IllegalArgumentException("Телефон в формате +996 555 123 456");
        }
        pending.contact = new TelegramContact(-Long.parseLong(digits), phone, name, null);
        return true;
    }

    private Pending active(String token) {
        if (token == null) return null;
        Pending pending = byToken.get(token);
        if (pending == null) return null;
        if (pending.createdAt.plus(TTL).isBefore(clock.instant())) {
            byToken.remove(token);
            return null;
        }
        return pending;
    }

    private void cleanup() {
        Instant limit = clock.instant().minus(TTL);
        byToken.entrySet().removeIf(e -> e.getValue().createdAt.isBefore(limit));
        tokenByChat.values().removeIf(token -> !byToken.containsKey(token));
    }
}
