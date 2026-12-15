package com.kettik.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Сотрудник Kettik с доступом в кабинет: у каждого свой вход (почта + пароль).
 * Аккаунты создаёт админ, сам зарегистрироваться нельзя. Пароль храним только как хэш BCrypt.
 */
@Entity
@Table(name = "staff")
public class Staff {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    /** Почта – это и логин. Храним в нижнем регистре, чтобы «Aliya@Gmail.com» и «aliya@gmail.com» были одним входом. */
    @Column(nullable = false, length = 200, unique = true)
    private String email;

    @Column(nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StaffRole role;

    /** Отключённый сотрудник войти не может (например, уволился). Историю его работы сохраняем. */
    @Column(nullable = false)
    private boolean active = true;

    /** Пароль задал админ – при первом входе сотрудник должен придумать свой. */
    @Column(nullable = false)
    private boolean mustChangePassword = true;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant lastLoginAt;

    protected Staff() {
        // нужен для JPA
    }

    public Staff(String name, String email, String passwordHash, StaffRole role) {
        this.name = name;
        this.email = normalizeEmail(email);
        this.passwordHash = passwordHash;
        this.role = role;
        this.createdAt = Instant.now();
    }

    public static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase();
    }

    /** Админ задал временный пароль (новый сотрудник или «забыл пароль»). */
    public void setTemporaryPassword(String passwordHash) {
        this.passwordHash = passwordHash;
        this.mustChangePassword = true;
    }

    /** Сотрудник сам придумал пароль. */
    public void changePassword(String passwordHash) {
        this.passwordHash = passwordHash;
        this.mustChangePassword = false;
    }

    public void rename(String name) { this.name = name; }
    public void setRole(StaffRole role) { this.role = role; }
    public void setActive(boolean active) { this.active = active; }
    public void loggedIn() { this.lastLoginAt = Instant.now(); }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public StaffRole getRole() { return role; }
    public boolean isActive() { return active; }
    public boolean isMustChangePassword() { return mustChangePassword; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastLoginAt() { return lastLoginAt; }
}
