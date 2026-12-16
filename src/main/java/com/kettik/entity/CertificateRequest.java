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
 * Заявка на подарочный сертификат с сайта. Это не оплата: менеджер связывается с покупателем,
 * принимает оплату и отмечает заявку «оформлен».
 */
@Entity
@Table(name = "certificate_requests")
public class CertificateRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant createdAt;

    /** Кто дарит – с ним связывается менеджер */
    @Column(nullable = false, length = 100)
    private String buyerName;

    @Column(nullable = false, length = 30)
    private String buyerPhone;

    /** Кому дарят – это имя пишем на сертификате */
    @Column(nullable = false, length = 100)
    private String recipientName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CertificateKind kind;

    /** Тур – для TOUR_DATE и TOUR_OPEN_DATE */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tour_id")
    private Tour tour;

    /** Дата выезда – только для TOUR_DATE */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trip_date_id")
    private TripDate tripDate;

    /** Сумма в сомах – только для AMOUNT */
    private Integer amount;

    /** Сколько человек поедут по сертификату (для сертификата на сумму – 1) */
    @Column(nullable = false)
    private int people;

    /** Поздравление на сертификате (необязательно) */
    @Column(length = 500)
    private String greeting;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CertificateStatus status = CertificateStatus.NEW;

    protected CertificateRequest() {
        // нужен для JPA
    }

    public CertificateRequest(Instant createdAt, String buyerName, String buyerPhone, String recipientName,
                              CertificateKind kind, Tour tour, TripDate tripDate, Integer amount, int people,
                              String greeting) {
        this.createdAt = createdAt;
        this.buyerName = buyerName;
        this.buyerPhone = buyerPhone;
        this.recipientName = recipientName;
        this.kind = kind;
        this.tour = tour;
        this.tripDate = tripDate;
        this.amount = amount;
        this.people = people;
        this.greeting = greeting;
    }

    /** Сколько стоит сертификат: сумма, или цена тура × людей (null, если цена тура «по запросу»). */
    public Integer getTotal() {
        if (kind == CertificateKind.AMOUNT) return amount;
        return tour == null || tour.getPrice() == null ? null : tour.getPrice() * people;
    }

    public void setStatus(CertificateStatus status) { this.status = status; }

    public Long getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public String getBuyerName() { return buyerName; }
    public String getBuyerPhone() { return buyerPhone; }
    public String getRecipientName() { return recipientName; }
    public CertificateKind getKind() { return kind; }
    public Tour getTour() { return tour; }
    public TripDate getTripDate() { return tripDate; }
    public Integer getAmount() { return amount; }
    public int getPeople() { return people; }
    public String getGreeting() { return greeting; }
    public CertificateStatus getStatus() { return status; }
}
