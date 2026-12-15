package com.kettik.entity;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Одноразовый код для сброса пароля. Храним только хэш кода, сам код уходит
 * клиенту в письме.
 */
@Entity
@Table(name = "password_reset_tokens")
public class PasswordResetToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    /** SHA-256 от кода, 64 символа. */
    @Column(nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(nullable = false)
    private Instant expiresAt;

    /** Когда код использовали. null – ещё не использован. */
    private Instant usedAt;

    protected PasswordResetToken() {
        // нужен для JPA
    }

    public PasswordResetToken(Customer customer, String tokenHash, Instant expiresAt) {
        this.customer = customer;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    /** Код можно использовать: ещё не использован и не истёк. */
    public boolean isUsable(Instant now) {
        return usedAt == null && now.isBefore(expiresAt);
    }

    public void markUsed(Instant now) {
        this.usedAt = now;
    }

    public Customer getCustomer() {
        return customer;
    }
}