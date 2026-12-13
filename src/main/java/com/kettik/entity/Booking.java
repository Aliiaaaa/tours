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
    @Column(nullable = false, length = 20)
    private BookingStatus status;

    /**
     * Статус брони до отмены выезда турфирмой. Нужен, чтобы при переносе вернуть его
     * (оплаченная бронь остаётся оплаченной) и чтобы знать, есть ли что возвращать.
     */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private BookingStatus statusBeforeTripCancel;

    /** Заметка менеджера: «перезвонить вечером», «оплатит наличными» и т.п. */
    @Column(length = 1000)
    private String managerNote;

    @Column(nullable = false)
    private Instant createdAt;

    /** Аккаунт клиента, если бронь сделана после входа (или привязана позже по подтверждённому телефону). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Customer customer;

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

    /** Бронь «живая»: клиент едет (не отказался, выезд не отменён, деньги не возвращены). */
    public boolean isActive() {
        return status == BookingStatus.NEW || status == BookingStatus.CONFIRMED || status == BookingStatus.PAID;
    }

    /** Турфирма отменила выезд: запоминаем прежний статус. */
    public void markTripCancelled() {
        this.statusBeforeTripCancel = this.status;
        this.status = BookingStatus.TRIP_CANCELLED;
    }

    /** Перенос на другую дату: прежний статус возвращается (оплаченная остаётся оплаченной). */
    public void transferTo(TripDate newTripDate) {
        this.tripDate = newTripDate;
        this.status = statusBeforeTripCancel != null ? statusBeforeTripCancel : BookingStatus.CONFIRMED;
        this.statusBeforeTripCancel = null;
    }

    /** После отмены выезда клиент выбрал возврат — бронь закрыта. */
    public void markRefunded() {
        this.status = BookingStatus.REFUNDED;
    }

    /** Была ли бронь оплачена до отмены выезда — тогда нужен возврат денег. */
    public boolean wasPaidBeforeTripCancel() {
        return statusBeforeTripCancel == BookingStatus.PAID;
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
    public BookingStatus getStatusBeforeTripCancel() { return statusBeforeTripCancel; }

    public Customer getCustomer() { return customer; }

    public void attachTo(Customer customer) { this.customer = customer; }

    public void setStatus(BookingStatus status) { this.status = status; }
    public void setManagerNote(String managerNote) { this.managerNote = managerNote; }
}
