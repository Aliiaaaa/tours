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
 * Бронь: кто, на какую дату и сколько человек.
 * Цена фиксируется в момент брони, чтобы не поменялась, если потом изменят цену тура.
 */
@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_date_id")
    private TripDate tripDate;

    @Column(nullable = false)
    private String customerName;

    @Column(nullable = false)
    private String phone;

    @Column(nullable = false)
    private int people;

    @Column(nullable = false)
    private int pricePerPerson;

    @Column(nullable = false)
    private int totalPrice;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BookingStatus status;

    /** Заметка менеджера: «перезвонить вечером», «оплатит наличными» и т.п. */
    @Column(length = 1000)
    private String managerNote;

    @Column(nullable = false)
    private Instant createdAt;

    protected Booking() {
        // нужен для JPA
    }

    public Booking(TripDate tripDate, String customerName, String phone, int people, int pricePerPerson) {
        this.tripDate = tripDate;
        this.customerName = customerName;
        this.phone = phone;
        this.people = people;
        this.pricePerPerson = pricePerPerson;
        this.totalPrice = pricePerPerson * people;
        this.status = BookingStatus.NEW;
        this.createdAt = Instant.now();
    }

    public boolean isCancelled() {
        return status == BookingStatus.CANCELLED;
    }

    public Long getId() { return id; }
    public TripDate getTripDate() { return tripDate; }
    public String getCustomerName() { return customerName; }
    public String getPhone() { return phone; }
    public int getPeople() { return people; }
    public int getPricePerPerson() { return pricePerPerson; }
    public int getTotalPrice() { return totalPrice; }
    public BookingStatus getStatus() { return status; }
    public String getManagerNote() { return managerNote; }
    public Instant getCreatedAt() { return createdAt; }

    public void setStatus(BookingStatus status) { this.status = status; }
    public void setManagerNote(String managerNote) { this.managerNote = managerNote; }
}
