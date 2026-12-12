package com.kettik.dto;

import java.time.LocalDate;

/** Дата выезда и свободные места — то, что показываем на странице тура. */
public record TripDateResponse(
        Long id,
        LocalDate departureDate,
        int capacity,
        int availableSeats
) {
}
