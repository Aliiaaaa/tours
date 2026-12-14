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

    /** Когда отправили напоминание «завтра выезд». null — ещё не отправляли. Нужно, чтобы не напомнить дважды. */
    private Instant reminderSentAt;

    /** Сколько уже заплатили, сом. Записывает менеджер, когда получил деньги. */
    @Column(nullable = false, columnDefinition = "integer default 0")
    private int paidAmount;

    /** Полная оплата или предоплата. null у старых броней — считаем полной. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private PaymentPlan paymentPlan;

    /** До какого момента нужно внести оплату, иначе бронь отменится. null — оплата внесена (или старая бронь). */
    private Instant paymentDeadline;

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

    /** Бронь отменена клиентом или сгорела без оплаты — места уже вернулись в продажу. */
    public boolean isCancelled() {
        return status == BookingStatus.CANCELLED || status == BookingStatus.EXPIRED;
    }

    /** Бронь «живая»: клиент едет (не отказался, выезд не отменён, деньги не возвращены). */
    public boolean isActive() {
        return status == BookingStatus.NEW || status == BookingStatus.CONFIRMED
                || status == BookingStatus.PREPAID || status == BookingStatus.PAID;
    }

    /** Живая бронь, за которую ещё ничего не заплатили. */
    public boolean isUnpaid() {
        return (status == BookingStatus.NEW || status == BookingStatus.CONFIRMED) && paidAmount == 0;
    }

    /**
     * Менеджер получил деньги. minimumPayment — сколько нужно, чтобы бронь держалась без срока
     * (предоплата или полная сумма). Набралась вся сумма — PAID, набрался минимум — PREPAID.
     */
    public void recordPayment(int amount, int minimumPayment) {
        this.paidAmount += amount;
        if (paidAmount >= totalPrice) {
            this.status = BookingStatus.PAID;
        } else if (paidAmount >= minimumPayment) {
            this.status = BookingStatus.PREPAID;
        }
        if (status == BookingStatus.PAID || status == BookingStatus.PREPAID) {
            this.paymentDeadline = null; // оплата внесена — бронь больше не сгорит
        }
    }

    /** Менеджер вручную поставил «Оплачено» — считаем, что заплатили всю сумму. */
    public void markFullyPaid() {
        this.paidAmount = totalPrice;
        this.status = BookingStatus.PAID;
        this.paymentDeadline = null;
    }

    /** Срок оплаты прошёл — бронь отменилась сама. */
    public void markExpired() {
        this.status = BookingStatus.EXPIRED;
        this.paymentDeadline = null;
    }

    /** Клиент отказался от оплаченной брони вовремя — менеджеру нужно вернуть деньги. */
    public void requestRefund() {
        this.status = BookingStatus.REFUND_REQUESTED;
    }

    /** Клиент сам перенёс бронь на другую дату того же тура. Статус и оплата не меняются. */
    public void moveTo(TripDate newTripDate) {
        this.tripDate = newTripDate;
        this.reminderSentAt = null; // о новой дате тоже нужно напомнить
    }

    public void setPaymentTerms(PaymentPlan plan, Instant deadline) {
        this.paymentPlan = plan;
        this.paymentDeadline = deadline;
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

    /** Деньги вернули (после отмены выезда или по запросу клиента) — бронь закрыта. */
    public void markRefunded() {
        this.status = BookingStatus.REFUNDED;
    }

    /** Была ли бронь оплачена (хотя бы предоплата) до отмены выезда — тогда нужен возврат денег. */
    public boolean wasPaidBeforeTripCancel() {
        return paidAmount > 0 || statusBeforeTripCancel == BookingStatus.PAID;
    }

    /** Сколько возвращать: что заплатили (у старых броней «Оплачено» без суммы — вся цена). */
    public int refundAmount() {
        if (paidAmount > 0) return paidAmount;
        return status == BookingStatus.PAID || statusBeforeTripCancel == BookingStatus.PAID ? totalPrice : 0;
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

    public Instant getReminderSentAt() { return reminderSentAt; }

    public void markReminderSent(Instant when) { this.reminderSentAt = when; }

    public void attachTo(Customer customer) { this.customer = customer; }

    public int getPaidAmount() { return paidAmount; }

    public PaymentPlan getPaymentPlan() { return paymentPlan == null ? PaymentPlan.FULL : paymentPlan; }

    public Instant getPaymentDeadline() { return paymentDeadline; }

    public void setStatus(BookingStatus status) { this.status = status; }
    public void setManagerNote(String managerNote) { this.managerNote = managerNote; }
}
