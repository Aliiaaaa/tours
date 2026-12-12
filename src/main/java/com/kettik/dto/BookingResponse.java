package com.kettik.dto;

import com.kettik.entity.BookingStatus;

import java.time.Instant;
import java.time.LocalDate;

/** Бронь — для клиента после оформления и для кабинета менеджера. */
public record BookingResponse(
        Long id,
        Long tourId,
        String tourName,
        LocalDate departureDate,
        String customerName,
        String phone,
        int people,
        int pricePerPerson,
        int totalPrice,
        BookingStatus status,
        String managerNote,
        Instant createdAt
) {
}
