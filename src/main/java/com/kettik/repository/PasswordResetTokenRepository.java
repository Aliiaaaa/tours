package com.kettik.repository;

import com.kettik.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    /** Найти код сброса пароля по его хэшу (SHA-256). */
    Optional<PasswordResetToken> findByTokenHash(String tokenHash);
}
