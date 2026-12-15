package com.kettik.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Клиент с аккаунтом. Пароля нет: входят через Telegram (подтверждённый номер) или Google (подтверждённая почта).
 * Один аккаунт может иметь оба способа входа.
 */
@Entity
@Table(name = "customers")
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 100)
    private String name;

    /** Телефон в виде +996555123456 (только «+» и цифры). */
    @Column(length = 20, unique = true)
    private String phone;

    /** true — номер подтверждён через Telegram; false — человек ввёл его сам. */
    @Column(nullable = false)
    private boolean phoneVerified;

    @Column(length = 200, unique = true)
    private String email;

    /** Чат с ботом: через него входим и шлём уведомления. */
    @Column(unique = true)
    private Long telegramChatId;

    @Column(length = 64)
    private String telegramUsername;

    /** Постоянный id пользователя Google («sub»). Почта может поменяться, sub — нет. */
    @Column(length = 64, unique = true)
    private String googleSub;

    /** Пароль для входа по почте (хэш BCrypt, сам пароль не храним). null – входит только через Telegram или Google. */
    @Column(length = 100)
    private String passwordHash;

    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean notificationsEnabled = true;

    @ElementCollection
    @CollectionTable(name = "customer_favorites", joinColumns = @JoinColumn(name = "customer_id"))
    @Column(name = "tour_id")
    private Set<Long> favorites = new LinkedHashSet<>();

    @Column(nullable = false)
    private Instant createdAt;

    protected Customer() {
        // нужен для JPA
    }

    public Customer(String name) {
        this.name = name;
        this.createdAt = Instant.now();
    }

    public static final int MAX_FAVORITES = 100;

    /** Номер подтвердил Telegram — записываем его как подтверждённый. */
    public void setVerifiedPhone(String phone) {
        this.phone = phone;
        this.phoneVerified = true;
    }

    /** Номер, который человек ввёл сам (например, при покупке). Подтверждённый номер не перезаписываем. */
    public void setUnverifiedPhone(String phone) {
        if (phoneVerified) return;
        this.phone = phone;
    }

    /** Убрать номер, который человек вписал сам, — если настоящий хозяин номера подтвердил его через Telegram. */
    public void forgetUnverifiedPhone() {
        if (!phoneVerified) this.phone = null;
    }

    public void linkTelegram(Long chatId, String username) {
        this.telegramChatId = chatId;
        this.telegramUsername = username;
    }

    public void linkGoogle(String sub, String email) {
        this.googleSub = sub;
        this.email = email;
    }

    /** Регистрация по почте: почта и хэш пароля. */
    public void setEmailLogin(String email, String passwordHash) {
        this.email = email;
        this.passwordHash = passwordHash;
    }

    /**
     * Убрать пароль. Нужно, когда в аккаунт с этой почтой вошли через Google: Google подтвердил, что почта
     * принадлежит этому человеку, а пароль мог задать кто угодно, кто знал адрес почты.
     */
    public void clearPassword() {
        this.passwordHash = null;
    }

    /** ФИО (хотя бы фамилия и имя) и номер WhatsApp – без них бронировать нельзя. */
    public boolean isProfileComplete() {
        return phone != null && name != null && name.trim().split("\\s+").length >= 2;
    }

    public void replaceFavorites(Set<Long> tourIds) {
        favorites.clear();
        tourIds.stream().limit(MAX_FAVORITES).forEach(favorites::add);
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getPhone() { return phone; }
    public boolean isPhoneVerified() { return phoneVerified; }
    public String getEmail() { return email; }
    public Long getTelegramChatId() { return telegramChatId; }
    public String getTelegramUsername() { return telegramUsername; }
    public String getGoogleSub() { return googleSub; }
    public String getPasswordHash() { return passwordHash; }
    public boolean isNotificationsEnabled() { return notificationsEnabled; }
    public Set<Long> getFavorites() { return favorites; }
    public Instant getCreatedAt() { return createdAt; }

    public void setName(String name) { this.name = name; }
    public void setNotificationsEnabled(boolean enabled) { this.notificationsEnabled = enabled; }
}
