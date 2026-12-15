package com.kettik.service;

import com.kettik.dto.ReportResponse;
import com.kettik.entity.Booking;
import com.kettik.entity.BookingEvent;
import com.kettik.entity.BookingEventType;
import com.kettik.repository.BookingEventRepository;
import com.kettik.repository.BookingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Отчёт за период: новые брони, оплаты, возвраты, отмены, кто из сотрудников сколько оплат записал.
 * Даты – по времени Бишкека (часы приложения настроены на Asia/Bishkek).
 */
@Service
@Transactional(readOnly = true)
public class ReportService {

    static final int MAX_DAYS = 366;
    /** Не сотрудники – в разбивке по сотрудникам их не показываем. */
    private static final Set<String> NOT_STAFF = Set.of(BookingHistory.CLIENT, BookingHistory.SYSTEM);

    private final BookingRepository bookingRepository;
    private final BookingEventRepository eventRepository;
    private final Clock clock;

    public ReportService(BookingRepository bookingRepository, BookingEventRepository eventRepository, Clock clock) {
        this.bookingRepository = bookingRepository;
        this.eventRepository = eventRepository;
        this.clock = clock;
    }

    /** from и to – включительно. Не указаны – сегодня. */
    public ReportResponse report(LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(clock);
        LocalDate start = from == null ? today : from;
        LocalDate end = to == null ? start : to;
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("Дата «по» раньше даты «с»");
        }
        if (ChronoUnit.DAYS.between(start, end) >= MAX_DAYS) {
            throw new IllegalArgumentException("Отчёт – не больше чем за год");
        }
        Instant fromInstant = start.atStartOfDay(clock.getZone()).toInstant();
        Instant toInstant = end.plusDays(1).atStartOfDay(clock.getZone()).toInstant();

        List<Booking> created = bookingRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(fromInstant, toInstant);
        List<BookingEvent> events = eventRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(fromInstant, toInstant);

        int payments = 0, paymentsSum = 0, refunds = 0, refundsSum = 0, cancelled = 0, expired = 0, tripCancelled = 0;
        Map<String, int[]> staff = new LinkedHashMap<>(); // имя → {оплат, сумма, всего действий}
        for (BookingEvent e : events) {
            BookingEventType type = e.getType();
            int amount = e.getAmount() == null ? 0 : e.getAmount();
            if (type == BookingEventType.PAYMENT) {
                payments++;
                paymentsSum += amount;
            } else if (type == BookingEventType.REFUND && amount > 0) {
                refunds++;
                refundsSum += amount;
            } else if (type == BookingEventType.CANCELLED || type == BookingEventType.REFUND_REQUEST) {
                cancelled++;
            } else if (type == BookingEventType.EXPIRED) {
                expired++;
            } else if (type == BookingEventType.TRIP_CANCELLED) {
                tripCancelled++;
            }
            if (!NOT_STAFF.contains(e.getActor())) {
                int[] line = staff.computeIfAbsent(e.getActor(), k -> new int[3]);
                if (type == BookingEventType.PAYMENT) {
                    line[0]++;
                    line[1] += amount;
                }
                line[2]++;
            }
        }

        Map<String, int[]> tours = new LinkedHashMap<>(); // тур → {броней, человек, сумма}
        for (Booking b : created) {
            int[] line = tours.computeIfAbsent(b.getTripDate().getTour().getName(), k -> new int[3]);
            line[0]++;
            line[1] += b.getPeople();
            line[2] += b.getTotalPrice();
        }

        List<ReportResponse.StaffLine> byStaff = staff.entrySet().stream()
                .map(en -> new ReportResponse.StaffLine(en.getKey(), en.getValue()[0], en.getValue()[1], en.getValue()[2]))
                .sorted(Comparator.comparingInt(ReportResponse.StaffLine::paymentsSum).reversed()
                        .thenComparing(ReportResponse.StaffLine::name))
                .toList();
        List<ReportResponse.TourLine> byTour = tours.entrySet().stream()
                .map(en -> new ReportResponse.TourLine(en.getKey(), en.getValue()[0], en.getValue()[1], en.getValue()[2]))
                .sorted(Comparator.comparingInt(ReportResponse.TourLine::bookings).reversed()
                        .thenComparing(ReportResponse.TourLine::tourName))
                .toList();

        return new ReportResponse(start, end,
                created.size(),
                created.stream().mapToInt(Booking::getPeople).sum(),
                created.stream().mapToInt(Booking::getTotalPrice).sum(),
                payments, paymentsSum, refunds, refundsSum, cancelled, expired, tripCancelled,
                byStaff, byTour);
    }
}
