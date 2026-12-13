package com.kettik.dto;

import com.kettik.entity.Country;
import com.kettik.entity.TourKind;

import java.time.LocalDate;

/** Карточка тура в списке на главной странице. coverPhoto — адрес обложки или null. */
public record TourSummaryResponse(
        Long id,
        String name,
        Country country,
        TourKind kind,
        int durationDays,
        Integer price,
        Integer oldPrice,
        Integer discountPercent,
        String organizerName,
        LocalDate nextDeparture,
        Integer nextAvailableSeats,
        String coverPhoto
) {
}
