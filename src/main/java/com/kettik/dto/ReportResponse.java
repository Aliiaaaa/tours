package com.kettik.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Отчёт за период (например, «за сегодня» – чтобы отправить шефу).
 * Новые брони считаем по дате создания; оплаты, возвраты и отмены – по истории броней.
 */
public record ReportResponse(
        LocalDate from,
        LocalDate to,
        int newBookings,
        int newPeople,
        int newBookingsSum,
        int payments,
        int paymentsSum,
        int refunds,
        int refundsSum,
        int cancelled,
        int expired,
        int tripCancelledBookings,
        List<StaffLine> byStaff,
        List<TourLine> byTour
) {
    /** Что сделал каждый сотрудник за период. */
    public record StaffLine(String name, int payments, int paymentsSum, int actions) {
    }

    /** Новые брони по турам. */
    public record TourLine(String tourName, int bookings, int people, int sum) {
    }
}
