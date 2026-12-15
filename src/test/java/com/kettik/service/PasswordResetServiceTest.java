package com.kettik.service;

import com.kettik.entity.Customer;
import com.kettik.entity.PasswordResetToken;
import com.kettik.exception.BookingException;
import com.kettik.exception.TooManyAttemptsException;
import com.kettik.repository.CustomerRepository;
import com.kettik.repository.PasswordResetTokenRepository;
import com.kettik.security.LoginAttemptLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

    private static final Instant NOW = Instant.parse("2027-03-01T10:00:00Z");

    @Mock private CustomerRepository customerRepository;
    @Mock private PasswordResetTokenRepository tokenRepository;
    @Mock private ObjectProvider<JavaMailSender> mailSenderProvider;
    @Mock private JavaMailSender mailSender;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Bishkek"));
    private Customer customer;

    @BeforeEach
    void setUp() {
        customer = new Customer("Торогелдиева Алия");
        customer.setEmailLogin("aliya@example.com", encoder.encode("old-password"));
        lenient().when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
    }

    private PasswordResetService service(String mailFrom) {
        PasswordResetService service = new PasswordResetService(customerRepository, tokenRepository,
                new LoginAttemptLimiter(clock), mailSenderProvider, clock, "http://localhost:5173/", mailFrom);
        service.setPasswordEncoder(encoder);
        return service;
    }

    @Test
    void requestReset_knownEmail_savesTokenHash_andSendsLink() {
        when(customerRepository.findByEmailIgnoreCase("aliya@example.com")).thenReturn(Optional.of(customer));

        service("kettik@gmail.com").requestReset("  Aliya@Example.com ");

        ArgumentCaptor<PasswordResetToken> saved = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(tokenRepository).save(saved.capture());
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(mail.capture());

        String text = mail.getValue().getText();
        assertThat(mail.getValue().getTo()).containsExactly("aliya@example.com");
        assertThat(text).contains("http://localhost:5173/reset-password?token=");
        String token = text.substring(text.indexOf("token=") + 6).split("\\s")[0];
        // в базе – хэш кода, а не сам код
        assertThat(saved.getValue()).extracting("tokenHash").isEqualTo(PasswordResetService.sha256(token));
        assertThat(saved.getValue().isUsable(NOW)).isTrue();
        assertThat(saved.getValue().isUsable(NOW.plus(PasswordResetService.TTL))).isFalse();
    }

    @Test
    void requestReset_unknownEmail_doesNothing_withoutError() {
        when(customerRepository.findByEmailIgnoreCase("nobody@example.com")).thenReturn(Optional.empty());

        service("kettik@gmail.com").requestReset("nobody@example.com");

        verify(tokenRepository, never()).save(any());
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void requestReset_mailNotConfigured_onlyLogsLink() {
        when(customerRepository.findByEmailIgnoreCase("aliya@example.com")).thenReturn(Optional.of(customer));

        service("").requestReset("aliya@example.com");

        verify(tokenRepository).save(any());
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void requestReset_tooOften_isBlocked() {
        when(customerRepository.findByEmailIgnoreCase("aliya@example.com")).thenReturn(Optional.of(customer));
        PasswordResetService service = service("");
        for (int i = 0; i < 5; i++) service.requestReset("aliya@example.com");

        assertThatThrownBy(() -> service.requestReset("aliya@example.com"))
                .isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    void resetPassword_validToken_changesPassword_andBurnsToken() {
        PasswordResetToken token = new PasswordResetToken(customer, PasswordResetService.sha256("code"),
                NOW.plusSeconds(60));
        when(tokenRepository.findByTokenHash(PasswordResetService.sha256("code"))).thenReturn(Optional.of(token));

        service("").resetPassword("code", "new-password");

        assertThat(encoder.matches("new-password", customer.getPasswordHash())).isTrue();
        assertThat(token.isUsable(NOW)).isFalse();
    }

    @Test
    void resetPassword_expiredOrUsedOrUnknownToken_isRejected() {
        PasswordResetToken expired = new PasswordResetToken(customer, PasswordResetService.sha256("old"),
                NOW.minusSeconds(1));
        when(tokenRepository.findByTokenHash(PasswordResetService.sha256("old"))).thenReturn(Optional.of(expired));
        when(tokenRepository.findByTokenHash(PasswordResetService.sha256("wrong"))).thenReturn(Optional.empty());
        PasswordResetService service = service("");

        assertThatThrownBy(() -> service.resetPassword("old", "new-password"))
                .isInstanceOf(BookingException.class).hasMessage(PasswordResetService.INVALID_LINK);
        assertThatThrownBy(() -> service.resetPassword("wrong", "new-password"))
                .isInstanceOf(BookingException.class);
        assertThat(encoder.matches("old-password", customer.getPasswordHash())).isTrue();
    }

    @Test
    void resetPassword_shortPassword_isRejected() {
        assertThatThrownBy(() -> service("").resetPassword("code", "123"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(tokenRepository, never()).findByTokenHash(any());
    }
}
