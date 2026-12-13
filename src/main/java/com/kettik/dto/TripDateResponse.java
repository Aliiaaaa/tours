package com.kettik.dto;

import com.kettik.entity.CancelReason;
import com.kettik.entity.TripStatus;

import java.time.LocalDate;

/**
 * Дата выезда для клиента: свободные места и состояние выезда.
 * peopleToGo — сколько человек не хватает до минимума группы (0 — набрано).
 */
public record TripDateResponse(
        Long id,
        LocalDate departureDate,
        int capacity,
        int availableSeats,
        TripStatus status,
        int peopleToGo,
        CancelReason cancelReason
) {
}
