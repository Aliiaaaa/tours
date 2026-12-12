package com.kettik.security;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Защита от перебора паролей: после 5 неудачных попыток входа под одним логином
 * следующие попытки отклоняются, пока не пройдёт 5 минут с первой из них.
 * Хранится в памяти — для одного сервера этого достаточно.
 */
@Component
public class LoginAttemptLimiter {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(5);

    private final Clock clock;
    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();

    public LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    public boolean isBlocked(String username) {
        Deque<Instant> attempts = failures.get(key(username));
        if (attempts == null) return false;
        synchronized (attempts) {
            dropOld(attempts);
            return attempts.size() >= MAX_FAILURES;
        }
    }

    public void recordFailure(String username) {
        Deque<Instant> attempts = failures.computeIfAbsent(key(username), k -> new ArrayDeque<>());
        synchronized (attempts) {
            dropOld(attempts);
            attempts.addLast(clock.instant());
        }
    }

    public void reset(String username) {
        failures.remove(key(username));
    }

    private void dropOld(Deque<Instant> attempts) {
        Instant border = clock.instant().minus(WINDOW);
        while (!attempts.isEmpty() && attempts.peekFirst().isBefore(border)) {
            attempts.pollFirst();
        }
    }

    private static String key(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }
}
