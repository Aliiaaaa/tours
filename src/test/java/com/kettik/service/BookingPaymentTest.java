package com.kettik.service;

import com.kettik.dto.BookingResponse;
import com.kettik.dto.CreateBookingRequest;
import com.kettik.entity.Booking;
import com.kettik.entity.BookingStatus;
import com.kettik.entity.Country;
import com.kettik.entity.Customer;
import com.kettik.entity.Organizer;
import com.kettik.entity.PaymentPlan;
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
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Оплата и отмена: бронь держится 2 дня без оплаты, предоплата для многодневных,
 * отказ с возвратом за 7+ дней, перенос за 3+ дня. «Сегодня» — 1 марта 2027, 10:00 по Бишкеку.
 */
@ExtendWith(MockitoExtension.class)
class BookingPaymentTest {

    private static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");
    private static final LocalDate TODAY = LocalDate.of(2027, 3, 1);

    @Mock private TelegramNotifier notifier;
    @Mock private CustomerService customerService;
    @Mock private BookingRepository bookingRepository;
    @Mock private TripDateRepository tripDateRepository;

    private Clock clock;
    private BookingService service;
    private Tour oneDay;
    private Tour multiDay;
    private Customer me;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(TODAY.atTime(10, 0).atZone(BISHKEK).toInstant(), BISHKEK);
        service = new BookingService(bookingRepository, tripDateRepository, clock, customerService, notifier,
                new BookingPolicy(clock, 48, 3000, 7, 3));
        Organizer kettik = new Organizer("Kettik", null, null);
        oneDay = new Tour(kettik, "Ала-Арча", Country.KG, TourKind.ONE_DAY, 1, 1100, null, null, null, List.of());
        multiDay = new Tour(kettik, "Сон-Куль", Country.KG, TourKind.MULTI_DAY, 2, 9500, null, null, null, List.of());
        ReflectionTestUtils.setField(oneDay, "id", 1L);
        ReflectionTestUtils.setField(multiDay, "id", 2L);
        me = new Customer("Алия");
        ReflectionTestUtils.setField(me, "id", 7L);
        lenient().when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private TripDate date(Tour tour, long id, int daysFromToday) {
        TripDate d = new TripDate(tour, TODAY.plusDays(daysFromToday), 18);
        ReflectionTestUtils.setField(d, "id", id);
        lenient().when(tripDateRepository.findByIdForUpdate(id)).thenReturn(Optional.of(d));
        return d;
    }

    private Booking myBooking(TripDate date, int people, long id) {
        date.reserveSeats(people);
        Booking b = new Booking(date, "Алия", "+996555123456", people, date.getTour().getPrice());
        ReflectionTestUtils.setField(b, "id", id);
        b.attachTo(me);
        lenient().when(bookingRepository.findById(id)).thenReturn(Optional.of(b));
        return b;
    }

    // ---------- Срок оплаты и предоплата ----------

    @Test
    void newBooking_mustBePaidWithin48Hours() {
        date(oneDay, 10L, 10);

        service.create(new CreateBookingRequest(10L, "Алия", "+996555123456", 1));

        ArgumentCaptor<Booking> saved = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(saved.capture());
        assertThat(saved.getValue().getPaymentDeadline()).isEqualTo(clock.instant().plus(Duration.ofHours(48)));
    }

    @Test
    void deadline_isNotLaterThanDepartureDay() {
        date(oneDay, 10L, 1); // выезд завтра — платить нужно до начала завтрашнего дня

        service.create(new CreateBookingRequest(10L, "Алия", "+996555123456", 1));

        ArgumentCaptor<Booking> saved = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(saved.capture());
        assertThat(saved.getValue().getPaymentDeadline()).isEqualTo(TODAY.plusDays(1).atStartOfDay(BISHKEK).toInstant());
    }

    @Test
    void prepayment_onOneDayTour_isRejected() {
        date(oneDay, 10L, 10);

        assertThatThrownBy(() -> service.create(
                new CreateBookingRequest(10L, "Алия", "+996555123456", 1, PaymentPlan.PREPAYMENT)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("многодневных");
    }

    @Test
    void prepayment_3000perPerson_keepsBooking_thenFullPaymentMakesItPaid() {
        TripDate d = date(multiDay, 20L, 20);
        Booking b = myBooking(d, 2, 5L);
        b.setPaymentTerms(PaymentPlan.PREPAYMENT, clock.instant().plus(Duration.ofHours(48)));

        BookingResponse after = service.recordPayment(5L, 6000); // 3000 × 2 человека

        assertThat(after.status()).isEqualTo(BookingStatus.PREPAID);
        assertThat(after.paidAmount()).isEqualTo(6000);
        assertThat(after.paymentDeadline()).isNull(); // предоплата внесена — бронь больше не сгорит

        assertThat(service.recordPayment(5L, 13000).status()).isEqualTo(BookingStatus.PAID);
    }

    @Test
    void payment_moreThanLeft_isRejected() {
        Booking b = myBooking(date(oneDay, 10L, 10), 1, 5L);

        assertThatThrownBy(() -> service.recordPayment(5L, 5000))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("1100");
        assertThat(b.getPaidAmount()).isZero();
    }

    @Test
    void unpaidBooking_expiresAfterDeadline_andSeatsReturn() {
        TripDate d = date(oneDay, 10L, 10);
        Booking b = myBooking(d, 2, 5L);
        b.setPaymentTerms(PaymentPlan.FULL, clock.instant().minusSeconds(60));
        when(bookingRepository.findByStatusInAndPaymentDeadlineBefore(anyCollection(), any())).thenReturn(List.of(b));

        assertThat(service.expireUnpaid()).isEqualTo(1);
        assertThat(b.getStatus()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(d.getAvailableSeats()).isEqualTo(18);
    }

    // ---------- Клиент отменяет или переносит сам ----------

    @Test
    void unpaidBooking_clientCancels_anyTimeBeforeDeparture() {
        TripDate d = date(oneDay, 10L, 2);
        Booking b = myBooking(d, 2, 5L);

        assertThat(service.clientCancel(7L, 5L).status()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(d.getAvailableSeats()).isEqualTo(18);
    }

    @Test
    void paidBooking_8daysBefore_refundRequested() {
        TripDate d = date(multiDay, 20L, 8);
        Booking b = myBooking(d, 1, 5L);
        b.markFullyPaid();

        BookingResponse r = service.clientCancel(7L, 5L);

        assertThat(r.status()).isEqualTo(BookingStatus.REFUND_REQUESTED);
        assertThat(d.getAvailableSeats()).isEqualTo(18);
        assertThat(b.refundAmount()).isEqualTo(9500);
    }

    @Test
    void paidBooking_5daysBefore_noRefund_butTransferOffered() {
        Booking b = myBooking(date(multiDay, 20L, 5), 1, 5L);
        b.markFullyPaid();

        assertThatThrownBy(() -> service.clientCancel(7L, 5L))
                .isInstanceOf(BookingException.class)
                .hasMessageContaining("перенести");
        assertThat(b.getStatus()).isEqualTo(BookingStatus.PAID);
    }

    @Test
    void paidBooking_2daysBefore_nothingAllowed() {
        Booking b = myBooking(date(multiDay, 20L, 2), 1, 5L);
        b.markFullyPaid();

        assertThatThrownBy(() -> service.clientCancel(7L, 5L)).hasMessageContaining("нельзя");
        assertThatThrownBy(() -> service.clientTransfer(7L, 5L, 21L)).isInstanceOf(BookingException.class);
    }

    @Test
    void transfer_4daysBefore_movesSeats_keepsPayment() {
        TripDate oldDate = date(multiDay, 20L, 4);
        TripDate newDate = date(multiDay, 21L, 18);
        Booking b = myBooking(oldDate, 2, 5L);
        b.recordPayment(6000, 6000);

        BookingResponse r = service.clientTransfer(7L, 5L, 21L);

        assertThat(r.departureDate()).isEqualTo(TODAY.plusDays(18));
        assertThat(r.paidAmount()).isEqualTo(6000);
        assertThat(oldDate.getAvailableSeats()).isEqualTo(18);
        assertThat(newDate.getAvailableSeats()).isEqualTo(16);
    }

    @Test
    void transfer_toAnotherTour_isRejected() {
        Booking b = myBooking(date(multiDay, 20L, 10), 1, 5L);
        date(oneDay, 30L, 12);

        assertThatThrownBy(() -> service.clientTransfer(7L, 5L, 30L)).hasMessageContaining("этого же тура");
    }

    @Test
    void someoneElsesBooking_looksNotFound() {
        myBooking(date(oneDay, 10L, 10), 1, 5L);

        assertThatThrownBy(() -> service.clientCancel(99L, 5L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void clientSeesWhatHeCanDo() {
        Booking b = myBooking(date(multiDay, 20L, 10), 1, 5L);
        b.markFullyPaid();
        when(bookingRepository.findByCustomerIdOrderByCreatedAtDesc(7L)).thenReturn(List.of(b));

        BookingResponse r = service.clientBookings(7L).get(0);

        assertThat(r.canCancel()).isFalse();
        assertThat(r.canRequestRefund()).isTrue();
        assertThat(r.canTransfer()).isTrue();
        assertThat(r.refundUntil()).isEqualTo(TODAY.plusDays(3));
        assertThat(r.transferUntil()).isEqualTo(TODAY.plusDays(7));
    }

    @Test
    void payment_isWrittenToHistory_withWhoDidIt() {
        BookingHistory history = org.mockito.Mockito.mock(BookingHistory.class);
        service.setHistory(history);
        Booking b = myBooking(date(oneDay, 10L, 10), 1, 5L);

        service.recordPayment(5L, 1000);

        verify(history).record(org.mockito.ArgumentMatchers.eq(b),
                org.mockito.ArgumentMatchers.eq(com.kettik.entity.BookingEventType.PAYMENT),
                org.mockito.ArgumentMatchers.eq(1000),
                org.mockito.ArgumentMatchers.contains("Записана оплата 1000 сом"));
    }
}
