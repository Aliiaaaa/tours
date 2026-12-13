package com.kettik.service;

import com.kettik.dto.CancelTripRequest;
import com.kettik.dto.CancelTripResponse;
import com.kettik.dto.ManagerTripResponse;
import com.kettik.entity.Booking;
import com.kettik.entity.BookingStatus;
import com.kettik.entity.CancelReason;
import com.kettik.entity.Country;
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

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/** Отмена и подтверждение выездов, напоминание «пора решить» за 5 дней. */
@ExtendWith(MockitoExtension.class)
class TripServiceTest {

    private static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");
    private static final LocalDate TODAY = LocalDate.of(2027, 3, 1);

    @Mock
    private TelegramNotifier notifier;
    @Mock
    private TripDateRepository tripDateRepository;
    @Mock
    private BookingRepository bookingRepository;

    private TripService tripService;
    private Tour kgTour;
    private Tour uzTour;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay(BISHKEK).toInstant(), BISHKEK);
        tripService = new TripService(tripDateRepository, bookingRepository, clock, 5, notifier);
        Organizer kettik = new Organizer("Kettik", null, null);
        kgTour = new Tour(kettik, "Ала-Арча", Country.KG, TourKind.ONE_DAY, 1, 1100, null, null, null, List.of());
        kgTour.setDepartureRules(false, 8);
        uzTour = new Tour(kettik, "Ташкент и Самарканд", Country.UZ, TourKind.MULTI_DAY, 3, 15500, null, null, null, List.of());
        uzTour.setDepartureRules(true, 1);
        lenient().when(bookingRepository.countByTripDateIdAndStatusIn(any(), any())).thenReturn(0L);
    }

    @Test
    void cancel_marksActiveBookings_andReturnsThemForNotification() {
        TripDate trip = new TripDate(kgTour, TODAY.plusDays(1), 18);
        trip.reserveSeats(4);
        Booking paid = new Booking(trip, "Алия", "+996 555 123 456", 2, 1100);
        paid.setStatus(BookingStatus.PAID);
        Booking fresh = new Booking(trip, "Бакыт", "+996 700 000 000", 2, 1100);
        when(tripDateRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(trip));
        when(bookingRepository.findByTripDateIdAndStatusIn(anyLong(), any())).thenReturn(List.of(paid, fresh));

        CancelTripResponse response = tripService.cancel(5L, new CancelTripRequest(CancelReason.WEATHER, " Снегопад на перевале "));

        assertThat(trip.getStatus()).isEqualTo(TripStatus.CANCELLED);
        assertThat(trip.getAvailableSeats()).isZero();
        assertThat(response.trip().cancelNote()).isEqualTo("Снегопад на перевале");
        assertThat(response.affectedBookings())
                .extracting(b -> b.customerName() + ":" + b.status())
                .containsExactly("Алия:TRIP_CANCELLED", "Бакыт:TRIP_CANCELLED");
        assertThat(response.affectedBookings().get(0).paidBeforeTripCancel()).isTrue();
    }

    @Test
    void cancel_guaranteedTripForLowDemand_isRejected() {
        TripDate trip = new TripDate(uzTour, TODAY.plusDays(3), 20);
        when(tripDateRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(trip));
        when(bookingRepository.findByTripDateIdAndStatusIn(anyLong(), any())).thenReturn(List.of());

        assertThatThrownBy(() -> tripService.cancel(6L, new CancelTripRequest(CancelReason.LOW_DEMAND, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Гарантированный");
        assertThat(trip.getStatus()).isEqualTo(TripStatus.CONFIRMED);
    }

    @Test
    void confirm_setsConfirmed() {
        TripDate trip = new TripDate(kgTour, TODAY.plusDays(4), 18);
        when(tripDateRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(trip));

        ManagerTripResponse response = tripService.confirm(5L);

        assertThat(response.status()).isEqualTo(TripStatus.CONFIRMED);
        assertThat(response.needsDecision()).isFalse();
    }

    @Test
    void upcoming_flagsRecruitingTripsFiveDaysBeforeDeparture() {
        TripDate soonRecruiting = new TripDate(kgTour, TODAY.plusDays(3), 18);
        TripDate farRecruiting = new TripDate(kgTour, TODAY.plusDays(10), 18);
        TripDate soonConfirmed = new TripDate(kgTour, TODAY.plusDays(2), 18);
        soonConfirmed.confirm();
        TripDate soonGuaranteed = new TripDate(uzTour, TODAY.plusDays(2), 20);
        when(tripDateRepository.findUpcomingWithTours(TODAY, TODAY.plusDays(30)))
                .thenReturn(List.of(soonRecruiting, farRecruiting, soonConfirmed, soonGuaranteed));

        List<ManagerTripResponse> trips = tripService.upcoming(30);

        assertThat(trips).extracting(ManagerTripResponse::needsDecision).containsExactly(true, false, false, false);
        assertThat(trips.get(0).decisionDeadline()).isEqualTo(TODAY.plusDays(3).minusDays(5));
        assertThat(trips.get(3).decisionDeadline()).isNull();
    }
}
