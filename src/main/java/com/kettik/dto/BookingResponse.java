package com.kettik.dto;

import com.kettik.entity.BookingStatus;
import com.kettik.entity.CancelReason;
import com.kettik.entity.Country;
import com.kettik.entity.PaymentPlan;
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
        boolean paidBeforeTripCancel,
        /** Сколько уже заплачено */
        int paidAmount,
        PaymentPlan paymentPlan,
        /** Сколько нужно внести, чтобы бронь не сгорела (предоплата или вся сумма) */
        int minimumPayment,
        /** До какого момента внести оплату; null — оплата внесена */
        Instant paymentDeadline,
        /** Клиент может отменить бронь сам (ещё не оплачена) */
        boolean canCancel,
        /** Клиент может отказаться с возвратом денег (оплачена, до выезда 7+ дней) */
        boolean canRequestRefund,
        /** Клиент может перенести на другую дату (до выезда 3+ дня) */
        boolean canTransfer,
        LocalDate refundUntil,
        LocalDate transferUntil,
        /* Дальше – про выезд, чтобы кабинет менеджера группировал брони по выездам и фильтровал */
        Long tripDateId,
        Country country,
        int durationDays,
        /** Сколько всего мест на выезде и сколько занято */
        int tripCapacity,
        int tripBookedSeats,
        /** Минимум людей, чтобы выезд состоялся (для «под набор»), и гарантирован ли выезд */
        int minGroupSize,
        boolean guaranteedDeparture
) {
}
