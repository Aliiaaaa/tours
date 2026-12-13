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
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;

/**
 * Конкретный выезд тура: «Ала-Арча, 6 марта, 18 мест в микроавтобусе».
 * Именно здесь хранится, сколько мест уже занято.
 */
@Entity
@Table(name = "trip_dates",
        uniqueConstraints = @UniqueConstraint(columnNames = {"tour_id", "departure_date"}))
public class TripDate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tour_id")
    private Tour tour;

    @Column(name = "departure_date", nullable = false)
    private LocalDate departureDate;

    /** Всего мест в группе. */
    @Column(nullable = false)
    private int capacity;

    /** Сколько мест уже забронировано. */
    @Column(nullable = false)
    private int bookedSeats;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TripStatus status;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private CancelReason cancelReason;

    @Column(length = 500)
    private String cancelNote;

    protected TripDate() {
        // нужен для JPA
    }

    public TripDate(Tour tour, LocalDate departureDate, int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("Количество мест должно быть больше нуля");
        }
        this.tour = tour;
        this.departureDate = departureDate;
        this.capacity = capacity;
        this.bookedSeats = 0;
        // Гарантированный выезд подтверждён сразу, остальные начинаются с набора группы
        this.status = tour != null && tour.isGuaranteedDeparture() ? TripStatus.CONFIRMED : TripStatus.RECRUITING;
    }

    /** Сколько мест ещё свободно. У отменённого выезда мест нет. */
    public int getAvailableSeats() {
        return isCancelled() ? 0 : capacity - bookedSeats;
    }

    public boolean isCancelled() {
        return status == TripStatus.CANCELLED;
    }

    /** Сколько человек не хватает до минимума группы (0 — набрано или выезд гарантированный). */
    public int getPeopleToGo() {
        if (tour == null || tour.isGuaranteedDeparture()) return 0;
        return Math.max(0, tour.getMinGroupSize() - bookedSeats);
    }

    /** Изменить число мест: не меньше уже забронированных. */
    public void changeCapacity(int newCapacity) {
        if (newCapacity < 1) {
            throw new IllegalArgumentException("Количество мест должно быть больше нуля");
        }
        if (newCapacity < bookedSeats) {
            throw new IllegalStateException("Уже забронировано " + bookedSeats + " мест — меньше поставить нельзя");
        }
        this.capacity = newCapacity;
    }

    /** Подтвердить выезд (группа набрана или менеджер решил ехать). */
    public void confirm() {
        if (isCancelled()) {
            throw new IllegalStateException("Отменённый выезд нельзя подтвердить");
        }
        this.status = TripStatus.CONFIRMED;
    }

    /** Отменить выезд. Брони на эту дату обрабатывает TripService. */
    public void cancel(CancelReason reason, String note) {
        if (isCancelled()) {
            throw new IllegalStateException("Выезд уже отменён");
        }
        if (reason == CancelReason.LOW_DEMAND && tour != null && tour.isGuaranteedDeparture()) {
            throw new IllegalStateException("Гарантированный выезд нельзя отменить из-за недобора");
        }
        this.status = TripStatus.CANCELLED;
        this.cancelReason = reason;
        this.cancelNote = note;
        this.bookedSeats = 0;
    }

    /**
     * Занять места. Проверку «хватает ли мест» делает сервис,
     * но и здесь стоит защита, чтобы мест никогда не стало меньше нуля.
     */
    public void reserveSeats(int people) {
        if (isCancelled()) {
            throw new IllegalStateException("Выезд отменён");
        }
        if (people <= 0) {
            throw new IllegalArgumentException("Количество человек должно быть больше нуля");
        }
        if (people > getAvailableSeats()) {
            throw new IllegalStateException("Недостаточно свободных мест");
        }
        this.bookedSeats += people;
        // Набрали минимум — выезд подтверждается сам
        if (status == TripStatus.RECRUITING && getPeopleToGo() == 0) {
            this.status = TripStatus.CONFIRMED;
        }
    }

    /** Вернуть места в продажу (например, при отмене брони). */
    public void releaseSeats(int people) {
        this.bookedSeats = Math.max(0, this.bookedSeats - people);
    }

    public Long getId() { return id; }
    public Tour getTour() { return tour; }
    public LocalDate getDepartureDate() { return departureDate; }
    public int getCapacity() { return capacity; }
    public int getBookedSeats() { return bookedSeats; }
    public TripStatus getStatus() { return status; }
    public CancelReason getCancelReason() { return cancelReason; }
    public String getCancelNote() { return cancelNote; }
}
