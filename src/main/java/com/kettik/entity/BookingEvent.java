package com.kettik.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Одна запись в истории брони: кто и что сделал. Например: «Айгерим – записала оплату 3 000 сом».
 * Кто: имя сотрудника, «Клиент» или «Система» (сделано автоматически, например бронь сгорела без оплаты).
 */
@Entity
@Table(name = "booking_events")
public class BookingEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id")
    private Booking booking;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false, length = 100)
    private String actor;

    @Column(nullable = false, length = 300)
    private String text;

    /** Тип события – для отчёта. У записей, сделанных до появления отчёта, может быть пустым. */
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private BookingEventType type;

    /** Сумма для оплат и возвратов, иначе null. */
    private Integer amount;

    protected BookingEvent() {
        // нужен для JPA
    }

    public BookingEvent(Booking booking, Instant createdAt, String actor, BookingEventType type, Integer amount, String text) {
        this.booking = booking;
        this.createdAt = createdAt;
        this.actor = actor;
        this.type = type;
        this.amount = amount;
        this.text = text.length() > 300 ? text.substring(0, 300) : text;
    }

    public Long getId() { return id; }
    public Booking getBooking() { return booking; }
    public Instant getCreatedAt() { return createdAt; }
    public String getActor() { return actor; }
    public String getText() { return text; }
    public BookingEventType getType() { return type; }
    public Integer getAmount() { return amount; }
}
