package com.kettik.entity;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TripDateTest {

    private TripDate newTripDate(int capacity) {
        return new TripDate(null, LocalDate.of(2027, 3, 6), capacity);
    }

    @Test
    void reserveSeats_reducesAvailableSeats() {
        TripDate date = newTripDate(10);

        date.reserveSeats(3);

        assertThat(date.getAvailableSeats()).isEqualTo(7);
        assertThat(date.getBookedSeats()).isEqualTo(3);
    }

    @Test
    void reserveSeats_moreThanAvailable_throws() {
        TripDate date = newTripDate(2);

        assertThatThrownBy(() -> date.reserveSeats(3))
                .isInstanceOf(IllegalStateException.class);
        assertThat(date.getAvailableSeats()).isEqualTo(2);
    }

    @Test
    void releaseSeats_neverGoesBelowZero() {
        TripDate date = newTripDate(5);
        date.reserveSeats(2);

        date.releaseSeats(10);

        assertThat(date.getBookedSeats()).isZero();
        assertThat(date.getAvailableSeats()).isEqualTo(5);
    }

    @Test
    void constructor_zeroCapacity_throws() {
        assertThatThrownBy(() -> newTripDate(0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
