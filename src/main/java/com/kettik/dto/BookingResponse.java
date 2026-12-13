package com.kettik.dto;

import com.kettik.entity.BookingStatus;
import com.kettik.entity.CancelReason;
import com.kettik.entity.TripStatus;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Бронь — для клиента после оформления и для кабинета менеджера.
 * tripStatus / cancelReason / cancelNote — что с выездом (чтобы клиент видел причину отмены).
 * paidBeforeTripCancel — была ли бронь оплачена до отмены выезда (значит, при возврате отдаём деньги).
 */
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
        Instant createdAt,
        TripStatus tripStatus,
        CancelReason cancelReason,
        String cancelNote,
        boolean paidBeforeTripCancel
) {
}
