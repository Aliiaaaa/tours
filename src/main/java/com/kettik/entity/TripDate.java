package com.kettik.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
    }

    /** Сколько мест ещё свободно. */
    public int getAvailableSeats() {
        return capacity - bookedSeats;
    }

    /**
     * Занять места. Проверку «хватает ли мест» делает сервис,
     * но и здесь стоит защита, чтобы мест никогда не стало меньше нуля.
     */
    public void reserveSeats(int people) {
        if (people <= 0) {
            throw new IllegalArgumentException("Количество человек должно быть больше нуля");
        }
        if (people > getAvailableSeats()) {
            throw new IllegalStateException("Недостаточно свободных мест");
        }
        this.bookedSeats += people;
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
}
