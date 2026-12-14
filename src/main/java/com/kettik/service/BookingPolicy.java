package com.kettik.service;

import com.kettik.entity.Booking;
import com.kettik.entity.PaymentPlan;
import com.kettik.entity.Tour;
import com.kettik.entity.TourKind;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Правила оплаты и отмены — все в одном месте, числа берутся из настроек (application.properties):
 *  - бронь без оплаты держится 2 дня (kettik.payment.hold-hours), потом отменяется;
 *  - многодневный тур можно забронировать предоплатой от 3000 сом за человека (kettik.payment.prepayment-per-person);
 *  - отказ с возвратом денег — не позже чем за 7 дней до выезда (kettik.booking.refund-days);
 *  - перенос на другую дату — не позже чем за 3 дня (kettik.booking.transfer-days);
 *  - позже — ни возврата, ни переноса.
 */
@Component
public class BookingPolicy {

    private final Clock clock;
    private final int holdHours;
    private final int prepaymentPerPerson;
    private final int refundDays;
    private final int transferDays;

    public BookingPolicy(Clock clock,
                         @Value("${kettik.payment.hold-hours:48}") int holdHours,
                         @Value("${kettik.payment.prepayment-per-person:3000}") int prepaymentPerPerson,
                         @Value("${kettik.booking.refund-days:7}") int refundDays,
                         @Value("${kettik.booking.transfer-days:3}") int transferDays) {
        this.clock = clock;
        this.holdHours = holdHours;
        this.prepaymentPerPerson = prepaymentPerPerson;
        this.refundDays = refundDays;
        this.transferDays = transferDays;
    }

    /** Что может сделать клиент со своей бронью прямо сейчас. */
    public record ClientActions(boolean canCancel, boolean canRequestRefund, boolean canTransfer,
                                LocalDate refundUntil, LocalDate transferUntil) {
    }

    public boolean prepaymentAllowed(Tour tour) {
        return tour.getKind() == TourKind.MULTI_DAY;
    }

    /** Сколько нужно заплатить, чтобы бронь не сгорела: предоплата или вся сумма. */
    public int minimumPayment(Booking booking) {
        if (booking.getPaymentPlan() == PaymentPlan.PREPAYMENT) {
            return Math.min(booking.getTotalPrice(), prepaymentPerPerson * booking.getPeople());
        }
        return booking.getTotalPrice();
    }

    /** Срок оплаты: через 2 дня после брони, но не позже начала дня выезда. */
    public Instant paymentDeadline(Instant bookedAt, LocalDate departure) {
        Instant hold = bookedAt.plus(Duration.ofHours(holdHours));
        Instant departureStart = departure.atStartOfDay(clock.getZone()).toInstant();
        return hold.isBefore(departureStart) ? hold : departureStart;
    }

    public long daysBefore(Booking booking) {
        return ChronoUnit.DAYS.between(LocalDate.now(clock), booking.getTripDate().getDepartureDate());
    }

    public ClientActions actions(Booking booking) {
        LocalDate departure = booking.getTripDate().getDepartureDate();
        long days = daysBefore(booking);
        boolean active = booking.isActive() && days >= 1;
        boolean unpaid = booking.isUnpaid();
        return new ClientActions(
                active && unpaid,
                active && !unpaid && days >= refundDays,
                active && days >= transferDays,
                departure.minusDays(refundDays),
                departure.minusDays(transferDays));
    }

    public int refundDays() { return refundDays; }
    public int transferDays() { return transferDays; }
    public int prepaymentPerPerson() { return prepaymentPerPerson; }
}
