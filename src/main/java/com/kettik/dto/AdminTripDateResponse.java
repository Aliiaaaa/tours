package com.kettik.dto;

import com.kettik.entity.TripStatus;

import java.time.LocalDate;

/** Дата выезда в админке. hasBookings — есть брони, значит удалить дату нельзя (только отменить выезд). */
public record AdminTripDateResponse(
        Long id,
        LocalDate departureDate,
        int capacity,
        int bookedSeats,
        TripStatus status,
        boolean hasBookings
) {
}
