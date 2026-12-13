package com.kettik.dto;

import com.kettik.entity.CancelReason;
import com.kettik.entity.Country;
import com.kettik.entity.TripStatus;

import java.time.LocalDate;

/**
 * Выезд в кабинете менеджера.
 * needsDecision — выезд «под набор», минимум не набран, а до выезда осталось 5 дней или меньше:
 * пора решить, едем или отменяем, и предупредить клиентов (decisionDeadline — крайний день).
 */
public record ManagerTripResponse(
        Long tripDateId,
        Long tourId,
        String tourName,
        Country country,
        LocalDate departureDate,
        int capacity,
        int bookedSeats,
        int minGroupSize,
        boolean guaranteedDeparture,
        TripStatus status,
        CancelReason cancelReason,
        String cancelNote,
        long activeBookings,
        boolean needsDecision,
        LocalDate decisionDeadline
) {
}
