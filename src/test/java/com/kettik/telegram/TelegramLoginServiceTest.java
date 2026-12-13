package com.kettik.telegram;

import com.kettik.telegram.TelegramLoginService.ContactResult;
import com.kettik.telegram.TelegramLoginService.PollStatus;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TelegramLoginServiceTest {

    /** Часы, которые можно двигать вперёд. */
    private static final class MovableClock extends Clock {
        Instant now = Instant.parse("2027-03-01T10:00:00Z");

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private final MovableClock clock = new MovableClock();
    private final TelegramLoginService service = new TelegramLoginService(clock);

    @Test
    void fullLogin_startThenContactThenPoll() {
        String token = service.start();
        assertThat(service.poll(token).status()).isEqualTo(PollStatus.WAITING);

        assertThat(service.onStart(111L, token)).isTrue();
        assertThat(service.poll(token).botOpened()).isTrue();

        assertThat(service.onContact(111L, 111L, 111L, "996555123456", "Алия", "aliya"))
                .isEqualTo(ContactResult.OK);

        var result = service.poll(token);
        assertThat(result.status()).isEqualTo(PollStatus.CONFIRMED);
        assertThat(result.contact().phone()).isEqualTo("996555123456");
        assertThat(result.contact().chatId()).isEqualTo(111L);
        // Подтверждённый токен одноразовый
        assertThat(service.poll(token).status()).isEqualTo(PollStatus.EXPIRED);
    }

    @Test
    void someoneElsesContact_isRejected() {
        String token = service.start();
        service.onStart(111L, token);

        assertThat(service.onContact(111L, 111L, 999L, "996700000000", "Чужой", null))
                .isEqualTo(ContactResult.NOT_OWN_CONTACT);
        assertThat(service.poll(token).status()).isEqualTo(PollStatus.WAITING);
    }

    @Test
    void contactWithoutStart_isNotLogin() {
        assertThat(service.onContact(111L, 111L, 111L, "996555123456", "Алия", null))
                .isEqualTo(ContactResult.NO_LOGIN);
    }

    @Test
    void tokenExpiresAfter10Minutes() {
        String token = service.start();
        clock.now = clock.now.plus(TelegramLoginService.TTL).plusSeconds(1);

        assertThat(service.onStart(111L, token)).isFalse();
        assertThat(service.poll(token).status()).isEqualTo(PollStatus.EXPIRED);
    }

    @Test
    void unknownToken_isRejected() {
        assertThat(service.onStart(111L, "выдуманный")).isFalse();
    }

    @Test
    void devConfirm_usesNegativeChatIdFromPhone() {
        String token = service.start();

        service.devConfirm(token, "+996 555 123 456", "Алия");

        var result = service.poll(token);
        assertThat(result.status()).isEqualTo(PollStatus.CONFIRMED);
        assertThat(result.contact().chatId()).isEqualTo(-996555123456L);
    }

    @Test
    void devConfirm_badPhone_throws() {
        String token = service.start();
        assertThatThrownBy(() -> service.devConfirm(token, "123", "Алия")).isInstanceOf(IllegalArgumentException.class);
    }
}
