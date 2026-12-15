package com.kettik.service;

import com.kettik.dto.BookingResponse;
import com.kettik.dto.CreateBookingRequest;
import com.kettik.dto.UpdateBookingRequest;
import com.kettik.entity.Booking;
import com.kettik.entity.Customer;
import com.kettik.entity.BookingStatus;
import com.kettik.entity.CancelReason;
import com.kettik.entity.Country;
import com.kettik.entity.Organizer;
import com.kettik.entity.Tour;
import com.kettik.entity.TourKind;
import com.kettik.entity.TripDate;
import com.kettik.exception.BookingException;
import com.kettik.exception.NotFoundException;
import com.kettik.repository.BookingRepository;
import com.kettik.repository.TripDateRepository;
import com.kettik.telegram.TelegramNotifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Юнит-тесты логики брони. База не нужна: репозитории подменены Mockito,
 * а «сегодня» всегда 1 марта 2027 благодаря фиксированным часам.
 */
@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    private static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");
    private static final LocalDate TODAY = LocalDate.of(2027, 3, 1);

    @Mock
    private TelegramNotifier notifier;
    @Mock
    private CustomerService customerService;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private TripDateRepository tripDateRepository;

    private BookingService bookingService;
    private Tour tour;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay(BISHKEK).toInstant(), BISHKEK);
        bookingService = new BookingService(bookingRepository, tripDateRepository, clock, customerService, notifier,
                new BookingPolicy(clock, 48, 3000, 7, 3));
        Organizer kettik = new Organizer("Kettik", "+996 555 000 000", "@kettik.kg");
        tour = new Tour(kettik, "Ала-Арча", Country.KG, TourKind.ONE_DAY, 1, 1100, null,
                "Чуйская область", "Описание", List.of("Трансфер"));
        ReflectionTestUtils.setField(tour, "id", 1L);
    }

    /** Выезд с бронью, который турфирма отменила из-за погоды. */
    private Booking bookingOnCancelledTrip(BookingStatus statusBefore) {
        TripDate cancelled = new TripDate(tour, TODAY.plusDays(2), 18);
        cancelled.reserveSeats(2);
        Booking booking = new Booking(cancelled, "Алия", "+996 555 123 456", 2, 1100);
        booking.setStatus(statusBefore);
        cancelled.cancel(CancelReason.WEATHER, "Снегопад");
        booking.markTripCancelled();
        return booking;
    }

    @Test
    void create_success_reservesSeatsAndCalculatesTotal() {
        TripDate date = new TripDate(tour, TODAY.plusDays(5), 10);
        when(tripDateRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(date));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingResponse response = bookingService.create(
                new CreateBookingRequest(1L, "Алия", "+996 555 123 456", 3));

        assertThat(response.totalPrice()).isEqualTo(3300);
        assertThat(response.status()).isEqualTo(BookingStatus.NEW);
        assertThat(date.getAvailableSeats()).isEqualTo(7);
    }

    @Test
    void create_notEnoughSeats_throwsAndSavesNothing() {
        TripDate date = new TripDate(tour, TODAY.plusDays(5), 2);
        when(tripDateRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(date));

        assertThatThrownBy(() -> bookingService.create(
                new CreateBookingRequest(1L, "Алия", "+996 555 123 456", 3)))
                .isInstanceOf(BookingException.class)
                .hasMessageContaining("осталось мест: 2");

        assertThat(date.getAvailableSeats()).isEqualTo(2);
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void create_pastDate_throws() {
        TripDate date = new TripDate(tour, TODAY.minusDays(1), 10);
        when(tripDateRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(date));

        assertThatThrownBy(() -> bookingService.create(
                new CreateBookingRequest(1L, "Алия", "+996 555 123 456", 1)))
                .isInstanceOf(BookingException.class)
                .hasMessageContaining("прошла");
    }

    @Test
    void create_priceOnRequest_throws() {
        tour.setPrice(null);
        TripDate date = new TripDate(tour, TODAY.plusDays(5), 10);
        when(tripDateRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(date));

        assertThatThrownBy(() -> bookingService.create(
                new CreateBookingRequest(1L, "Алия", "+996 555 123 456", 1)))
                .isInstanceOf(BookingException.class);
    }

    @Test
    void create_unknownTripDate_throwsNotFound() {
        when(tripDateRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingService.create(
                new CreateBookingRequest(99L, "Алия", "+996 555 123 456", 1)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void update_cancel_releasesSeats() {
        TripDate date = new TripDate(tour, TODAY.plusDays(5), 10);
        date.reserveSeats(4);
        Booking booking = new Booking(date, "Алия", "+996 555 123 456", 4, 1100);
        when(bookingRepository.findById(7L)).thenReturn(Optional.of(booking));
        when(tripDateRepository.findByIdForUpdate(any())).thenReturn(Optional.of(date));

        BookingResponse response = bookingService.update(7L,
                new UpdateBookingRequest(BookingStatus.CANCELLED, "Клиент передумал"));

        assertThat(response.status()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(response.managerNote()).isEqualTo("Клиент передумал");
        assertThat(date.getAvailableSeats()).isEqualTo(10);
    }

    @Test
    void update_reopenCancelledBooking_throws() {
        TripDate date = new TripDate(tour, TODAY.plusDays(5), 10);
        Booking booking = new Booking(date, "Алия", "+996 555 123 456", 2, 1100);
        booking.setStatus(BookingStatus.CANCELLED);
        when(bookingRepository.findById(7L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.update(7L,
                new UpdateBookingRequest(BookingStatus.CONFIRMED, null)))
                .isInstanceOf(BookingException.class);
    }

    @Test
    void update_confirm_doesNotTouchSeats() {
        TripDate date = new TripDate(tour, TODAY.plusDays(5), 10);
        date.reserveSeats(2);
        Booking booking = new Booking(date, "Алия", "+996 555 123 456", 2, 1100);
        when(bookingRepository.findById(7L)).thenReturn(Optional.of(booking));

        bookingService.update(7L, new UpdateBookingRequest(BookingStatus.CONFIRMED, null));

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(date.getAvailableSeats()).isEqualTo(8);
        verify(tripDateRepository, never()).findByIdForUpdate(any());
    }

    @Test
    void create_withAccount_attachesBookingAndNotifies() {
        TripDate date = new TripDate(tour, TODAY.plusDays(5), 10);
        when(tripDateRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(date));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        Customer customer = new Customer("Алия");
        when(customerService.find(7L)).thenReturn(customer);

        bookingService.create(new CreateBookingRequest(1L, "Алия", "+996 555 123 456", 2), 7L);

        ArgumentCaptor<Booking> saved = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(saved.capture());
        assertThat(saved.getValue().getCustomer()).isSameAs(customer);
        verify(customerService).rememberPhoneFromBooking(customer, "+996 555 123 456");
        verify(notifier).notify(eq(customer), contains("создана"));
    }

    @Test
    void create_onCancelledTrip_throws() {
        TripDate date = new TripDate(tour, TODAY.plusDays(5), 10);
        date.cancel(CancelReason.WEATHER, null);
        when(tripDateRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(date));

        assertThatThrownBy(() -> bookingService.create(
                new CreateBookingRequest(1L, "Алия", "+996 555 123 456", 1)))
                .isInstanceOf(BookingException.class)
                .hasMessageContaining("отменён");
    }

    @Test
    void update_bookingOnCancelledTrip_throws() {
        Booking booking = bookingOnCancelledTrip(BookingStatus.PAID);
        when(bookingRepository.findById(7L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.update(7L, new UpdateBookingRequest(BookingStatus.CONFIRMED, null)))
                .isInstanceOf(BookingException.class);
    }

    @Test
    void update_sameStatus_onlySavesNote_evenOnCancelledTrip() {
        Booking booking = bookingOnCancelledTrip(BookingStatus.PAID);
        when(bookingRepository.findById(7L)).thenReturn(Optional.of(booking));

        BookingResponse response = bookingService.update(7L,
                new UpdateBookingRequest(BookingStatus.TRIP_CANCELLED, "  Хочет перенос на январь "));

        assertThat(response.status()).isEqualTo(BookingStatus.TRIP_CANCELLED);
        assertThat(response.managerNote()).isEqualTo("Хочет перенос на январь");
    }

    @Test
    void response_carriesTripInfoForManagerCabinet() {
        TripDate date = new TripDate(tour, TODAY.plusDays(5), 10);
        date.reserveSeats(3);
        Booking booking = new Booking(date, "Алия", "+996 555 123 456", 3, 1100);
        when(bookingRepository.findById(7L)).thenReturn(Optional.of(booking));

        BookingResponse response = bookingService.update(7L, new UpdateBookingRequest(BookingStatus.NEW, null));

        assertThat(response.country()).isEqualTo(tour.getCountry());
        assertThat(response.durationDays()).isEqualTo(tour.getDurationDays());
        assertThat(response.tripCapacity()).isEqualTo(10);
        assertThat(response.tripBookedSeats()).isEqualTo(3);
        assertThat(response.minGroupSize()).isEqualTo(tour.getMinGroupSize());
    }

    @Test
    void transfer_movesBookingAndKeepsPaidStatus() {
        Booking booking = bookingOnCancelledTrip(BookingStatus.PAID);
        TripDate newDate = new TripDate(tour, TODAY.plusDays(9), 18);
        when(bookingRepository.findById(7L)).thenReturn(Optional.of(booking));
        when(tripDateRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(newDate));

        BookingResponse response = bookingService.transfer(7L, 2L);

        assertThat(response.status()).isEqualTo(BookingStatus.PAID);
        assertThat(response.departureDate()).isEqualTo(TODAY.plusDays(9));
        assertThat(response.managerNote()).contains("Перенесено с");
        assertThat(newDate.getBookedSeats()).isEqualTo(2);
    }

    @Test
    void transfer_toAnotherTour_throws() {
        Booking booking = bookingOnCancelledTrip(BookingStatus.NEW);
        Tour other = new Tour(new Organizer("Kettik", null, null), "Каньоны", Country.KG, TourKind.ONE_DAY, 1, 2200, null,
                null, null, List.of());
        ReflectionTestUtils.setField(other, "id", 2L);
        when(bookingRepository.findById(7L)).thenReturn(Optional.of(booking));
        when(tripDateRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(new TripDate(other, TODAY.plusDays(9), 18)));

        assertThatThrownBy(() -> bookingService.transfer(7L, 3L))
                .isInstanceOf(BookingException.class)
                .hasMessageContaining("этого же тура");
    }

    @Test
    void transfer_notEnoughSeats_throws() {
        Booking booking = bookingOnCancelledTrip(BookingStatus.NEW);
        TripDate almostFull = new TripDate(tour, TODAY.plusDays(9), 1);
        when(bookingRepository.findById(7L)).thenReturn(Optional.of(booking));
        when(tripDateRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(almostFull));

        assertThatThrownBy(() -> bookingService.transfer(7L, 2L))
                .isInstanceOf(BookingException.class)
                .hasMessageContaining("осталось мест: 1");
    }

    @Test
    void transfer_activeBooking_throws() {
        TripDate date = new TripDate(tour, TODAY.plusDays(5), 10);
        Booking booking = new Booking(date, "Алия", "+996 555 123 456", 1, 1100);
        when(bookingRepository.findById(7L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.transfer(7L, 2L)).isInstanceOf(BookingException.class);
    }

    @Test
    void refund_paidBooking_closesWithFullAmount() {
        Booking booking = bookingOnCancelledTrip(BookingStatus.PAID);
        when(bookingRepository.findById(7L)).thenReturn(Optional.of(booking));

        BookingResponse response = bookingService.refund(7L);

        assertThat(response.status()).isEqualTo(BookingStatus.REFUNDED);
        assertThat(response.paidBeforeTripCancel()).isTrue();
        assertThat(response.managerNote()).contains("Возврат 100%: 2200 сом");
    }
}
