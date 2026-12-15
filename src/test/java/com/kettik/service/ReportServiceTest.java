package com.kettik.service;

import com.kettik.dto.ReportResponse;
import com.kettik.entity.Booking;
import com.kettik.entity.BookingEvent;
import com.kettik.entity.BookingEventType;
import com.kettik.entity.Country;
import com.kettik.entity.Organizer;
import com.kettik.entity.Tour;
import com.kettik.entity.TourKind;
import com.kettik.entity.TripDate;
import com.kettik.repository.BookingEventRepository;
import com.kettik.repository.BookingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    // 15 декабря, 10:00 по Бишкеку
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-15T04:00:00Z"), ZoneId.of("Asia/Bishkek"));

    @Mock private BookingRepository bookingRepository;
    @Mock private BookingEventRepository eventRepository;

    @Test
    void todayReport_countsBookingsPaymentsCancellations_andStaff() {
        Tour tour = new Tour(new Organizer("Kettik", null, null), "Сон-Куль", Country.KG, TourKind.MULTI_DAY, 2, 9500,
                null, null, null, List.of());
        TripDate date = new TripDate(tour, LocalDate.of(2026, 12, 20), 18);
        Booking b1 = new Booking(date, "Алия", "+996555123456", 2, 9500);
        Booking b2 = new Booking(date, "Бек", "+996555000000", 1, 9500);
        Instant now = clock.instant();
        // Бишкекский день 15.12 = с 14.12 18:00 до 15.12 18:00 по UTC
        when(bookingRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                Instant.parse("2026-12-14T18:00:00Z"), Instant.parse("2026-12-15T18:00:00Z"))).thenReturn(List.of(b1, b2));
        when(eventRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(any(), any())).thenReturn(List.of(
                new BookingEvent(b1, now, "Айгерим", BookingEventType.PAYMENT, 6000, "Записана оплата 6000 сом"),
                new BookingEvent(b1, now, "Айгерим", BookingEventType.STATUS, null, "Статус: Новая → Подтверждена"),
                new BookingEvent(b2, now, "Бакыт", BookingEventType.PAYMENT, 9500, "Записана оплата 9500 сом"),
                new BookingEvent(b2, now, "Клиент", BookingEventType.CANCELLED, null, "Отменил(а) бронь на сайте"),
                new BookingEvent(b2, now, "Система", BookingEventType.EXPIRED, null, "Не оплачена вовремя")));

        ReportResponse r = new ReportService(bookingRepository, eventRepository, clock).report(null, null);

        assertThat(r.from()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(r.newBookings()).isEqualTo(2);
        assertThat(r.newPeople()).isEqualTo(3);
        assertThat(r.newBookingsSum()).isEqualTo(28500);
        assertThat(r.payments()).isEqualTo(2);
        assertThat(r.paymentsSum()).isEqualTo(15500);
        assertThat(r.cancelled()).isEqualTo(1);
        assertThat(r.expired()).isEqualTo(1);
        // Клиент и Система – не сотрудники; первым идёт тот, кто записал больше оплат
        assertThat(r.byStaff()).extracting(ReportResponse.StaffLine::name).containsExactly("Бакыт", "Айгерим");
        assertThat(r.byStaff().get(1).actions()).isEqualTo(2);
        assertThat(r.byTour()).containsExactly(new ReportResponse.TourLine("Сон-Куль", 2, 3, 28500));
    }

    @Test
    void wrongPeriod_isRejected() {
        ReportService service = new ReportService(bookingRepository, eventRepository, clock);
        assertThatThrownBy(() -> service.report(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1)))
                .hasMessageContaining("раньше");
    }
}
