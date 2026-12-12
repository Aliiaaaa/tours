package com.kettik.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class LoginAttemptLimiterTest {

    /** Часы, которые можно «подкрутить» вперёд прямо в тесте. */
    static class MutableClock extends Clock {
        private Instant now = Instant.parse("2027-03-01T10:00:00Z");

        void plus(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final MutableClock clock = new MutableClock();
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(clock);

    @Test
    void blocksAfterFiveFailures() {
        for (int i = 0; i < 4; i++) limiter.recordFailure("manager");
        assertThat(limiter.isBlocked("manager")).isFalse();

        limiter.recordFailure("manager");
        assertThat(limiter.isBlocked("manager")).isTrue();
        // регистр логина не важен
        assertThat(limiter.isBlocked("MANAGER")).isTrue();
    }

    @Test
    void unblocksAfterFiveMinutes() {
        for (int i = 0; i < 5; i++) limiter.recordFailure("manager");

        clock.plus(Duration.ofMinutes(5).plusSeconds(1));

        assertThat(limiter.isBlocked("manager")).isFalse();
    }

    @Test
    void successfulLoginResetsCounter() {
        for (int i = 0; i < 4; i++) limiter.recordFailure("manager");
        limiter.reset("manager");
        limiter.recordFailure("manager");

        assertThat(limiter.isBlocked("manager")).isFalse();
    }
}
