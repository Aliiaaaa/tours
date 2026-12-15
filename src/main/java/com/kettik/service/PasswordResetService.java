package com.kettik.service;

import com.kettik.entity.Customer;
import com.kettik.entity.PasswordResetToken;
import com.kettik.exception.BookingException;
import com.kettik.exception.TooManyAttemptsException;
import com.kettik.repository.CustomerRepository;
import com.kettik.repository.PasswordResetTokenRepository;
import com.kettik.security.LoginAttemptLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;

/**
 * «Забыли пароль?»
 *  1. requestReset(почта) – придумываем случайный код, в базу кладём только его хэш,
 *     клиенту отправляем письмо со ссылкой /reset-password?token=КОД. Код живёт 30 минут.
 *  2. resetPassword(код, новый пароль) – проверяем код (есть, не истёк, не использован),
 *     сохраняем хэш нового пароля, код «сжигаем».
 * Пока почта не настроена (нет MAIL_USERNAME), ссылка просто пишется в лог – как режим разработки у Telegram.
 */
@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    static final Duration TTL = Duration.ofMinutes(30);
    static final String INVALID_LINK = "Ссылка недействительна или устарела – запросите новую";

    private final CustomerRepository customerRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final LoginAttemptLimiter limiter;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final Clock clock;
    private final String siteUrl;
    private final String mailFrom;
    private final SecureRandom random = new SecureRandom();
    private PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public PasswordResetService(CustomerRepository customerRepository,
                                PasswordResetTokenRepository tokenRepository,
                                LoginAttemptLimiter limiter,
                                ObjectProvider<JavaMailSender> mailSender,
                                Clock clock,
                                @Value("${kettik.site-url:http://localhost:5173}") String siteUrl,
                                @Value("${spring.mail.username:}") String mailFrom) {
        this.customerRepository = customerRepository;
        this.tokenRepository = tokenRepository;
        this.limiter = limiter;
        this.mailSender = mailSender;
        this.clock = clock;
        this.siteUrl = siteUrl.endsWith("/") ? siteUrl.substring(0, siteUrl.length() - 1) : siteUrl;
        this.mailFrom = mailFrom;
    }

    @Autowired(required = false)
    public void setPasswordEncoder(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Отправить ссылку для сброса. Ответ сайта одинаковый, есть такая почта или нет, –
     * чтобы по этой форме нельзя было узнать, кто зарегистрирован.
     */
    @Transactional
    public void requestReset(String rawEmail) {
        String email = rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
        String limitKey = "reset:" + email;
        if (limiter.isBlocked(limitKey)) {
            throw new TooManyAttemptsException("Слишком много запросов – попробуйте через 5 минут");
        }
        limiter.recordFailure(limitKey); // считаем каждый запрос: не больше 5 писем за 5 минут на одну почту

        Optional<Customer> found = customerRepository.findByEmailIgnoreCase(email);
        if (found.isEmpty()) {
            log.info("Сброс пароля: почта {} не найдена – письмо не отправляем", email);
            return;
        }
        Customer customer = found.get();

        String token = newToken();
        tokenRepository.save(new PasswordResetToken(customer, sha256(token), clock.instant().plus(TTL)));
        String link = siteUrl + "/reset-password?token=" + token;
        sendLink(customer, link);
    }

    /** Задать новый пароль по коду из письма. */
    @Transactional
    public Customer resetPassword(String token, String newPassword) {
        if (newPassword == null || newPassword.length() < 8 || newPassword.length() > 100) {
            throw new IllegalArgumentException("Пароль – от 8 символов");
        }
        Instant now = clock.instant();
        PasswordResetToken resetToken = tokenRepository.findByTokenHash(sha256(token == null ? "" : token))
                .filter(t -> t.isUsable(now))
                .orElseThrow(() -> new BookingException(INVALID_LINK));

        Customer customer = resetToken.getCustomer();
        customer.setEmailLogin(customer.getEmail(), passwordEncoder.encode(newPassword));
        resetToken.markUsed(now);
        limiter.reset(customer.getEmail()); // после смены пароля снимаем блокировку входа
        return customerRepository.save(customer);
    }

    private void sendLink(Customer customer, String link) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null || mailFrom.isBlank()) {
            log.warn("Почта не настроена (нет MAIL_USERNAME). Ссылка для сброса пароля {}: {}", customer.getEmail(), link);
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(customer.getEmail());
        message.setSubject("Kettik: сброс пароля");
        message.setText("""
                Здравствуйте%s!

                Чтобы задать новый пароль, откройте ссылку (она работает 30 минут и только один раз):
                %s

                Если вы не просили сбросить пароль, просто не обращайте внимания на это письмо.

                Kettik
                """.formatted(customer.getName() == null ? "" : ", " + customer.getName(), link));
        sender.send(message);
    }

    /** 32 случайных байта → строка для ссылки (без +, / и =). */
    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
