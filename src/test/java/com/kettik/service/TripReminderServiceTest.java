package com.kettik.service;

import com.kettik.entity.Booking;
import com.kettik.entity.BookingStatus;
import com.kettik.entity.Country;
import com.kettik.entity.Customer;
import com.kettik.entity.Organizer;
import com.kettik.entity.Tour;
import com.kettik.entity.TourKind;
import com.kettik.entity.TripDate;
import com.kettik.entity.TripStatus;
import com.kettik.repository.BookingRepository;
import com.kettik.repository.TripDateRepository;
import com.kettik.telegram.TelegramNotifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TripReminderServiceTest {

    private static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");
    private static final LocalDate TODAY = LocalDate.of(2027, 3, 5);

    @Mock private TripDateRepository tripDateRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private TelegramNotifier notifier;

    private TripReminderService service;
    private TripDate tomorrowTrip;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atTime(19, 0).atZone(BISHKEK).toInstant(), BISHKEK);
        service = new TripReminderService(tripDateRepository, bookingRepository, notifier, clock);
        Tour tour = new Tour(new Organizer("Kettik", null, null), "Ала-Арча", Country.KG, TourKind.ONE_DAY, 1, 1100,
                null, null, null, List.of());
        tour.setMeeting(LocalTime.of(7, 0), "ЖД вокзал Бишкек-2");
        tomorrowTrip = new TripDate(tour, TODAY.plusDays(1), 18);
        ReflectionTestUtils.setField(tomorrowTrip, "id", 10L);
        when(tripDateRepository.findByDepartureDateAndStatus(TODAY.plusDays(1), TripStatus.CONFIRMED))
                .thenReturn(List.of(tomorrowTrip));
    }

    private Booking booking(Customer customer) {
        Booking b = new Booking(tomorrowTrip, "Алия", "+996555123456", 2, 1100);
        b.attachTo(customer);
        return b;
    }

    private static Customer withTelegram(long chatId) {
        Customer c = new Customer("Алия");
        c.linkTelegram(chatId, null);
        return c;
    }

    @Test
    void remindsCustomersWithTelegram_withMeetingTimeAndPlace() {
        Customer customer = withTelegram(111L);
        Booking b = booking(customer);
        when(bookingRepository.findByTripDateIdAndStatusIn(eq(10L), any())).thenReturn(List.of(b));

        assertThat(service.sendTomorrowReminders()).isEqualTo(1);

        verify(notifier).notify(eq(customer), argThat(text ->
                text.contains("завтра выезд") && text.contains("Сбор: 07:00, ЖД вокзал Бишкек-2")));
        assertThat(b.getReminderSentAt()).isNotNull();
    }

    @Test
    void doesNotRemindTwice() {
        Booking b = booking(withTelegram(111L));
        b.markReminderSent(TODAY.atStartOfDay(BISHKEK).toInstant());
        when(bookingRepository.findByTripDateIdAndStatusIn(eq(10L), any())).thenReturn(List.of(b));

        assertThat(service.sendTomorrowReminders()).isZero();
        verify(notifier, never()).notify(any(), any());
    }

    @Test
    void skipsBookingsWithoutTelegramOrAccount() {
        Booking noAccount = booking(null);
        Booking noTelegram = booking(new Customer("Без Telegram"));
        when(bookingRepository.findByTripDateIdAndStatusIn(eq(10L), any())).thenReturn(List.of(noAccount, noTelegram));

        assertThat(service.sendTomorrowReminders()).isZero();
        verify(notifier, never()).notify(any(), any());
    }

    @Test
    void asksOnlyForActiveBookings() {
        when(bookingRepository.findByTripDateIdAndStatusIn(eq(10L), any())).thenReturn(List.of());

        service.sendTomorrowReminders();

        verify(bookingRepository).findByTripDateIdAndStatusIn(eq(10L),
                argThat(statuses -> statuses.contains(BookingStatus.PAID) && !statuses.contains(BookingStatus.CANCELLED)));
    }
}
