package com.kettik.service;

import com.kettik.dto.CertificateResponse;
import com.kettik.dto.CreateCertificateRequest;
import com.kettik.entity.CertificateKind;
import com.kettik.entity.CertificateRequest;
import com.kettik.entity.CertificateStatus;
import com.kettik.entity.Country;
import com.kettik.entity.Organizer;
import com.kettik.entity.Tour;
import com.kettik.entity.TourKind;
import com.kettik.entity.TripDate;
import com.kettik.exception.BookingException;
import com.kettik.exception.TooManyAttemptsException;
import com.kettik.repository.CertificateRequestRepository;
import com.kettik.repository.TourRepository;
import com.kettik.repository.TripDateRepository;
import com.kettik.security.LoginAttemptLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CertificateServiceTest {

    private static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 16);

    @Mock private CertificateRequestRepository certificateRepository;
    @Mock private TourRepository tourRepository;
    @Mock private TripDateRepository tripDateRepository;

    private CertificateService service;
    private Tour tour;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay(BISHKEK).toInstant(), BISHKEK);
        service = new CertificateService(certificateRepository, tourRepository, tripDateRepository,
                new LoginAttemptLimiter(clock), clock);
        tour = new Tour(new Organizer("Организатор", null, null), "Сары-Челек", Country.KG, TourKind.MULTI_DAY, 3,
                8990, null, null, null, List.of());
        ReflectionTestUtils.setField(tour, "id", 15L);
        lenient().when(tourRepository.findById(15L)).thenReturn(Optional.of(tour));
        lenient().when(certificateRepository.save(any(CertificateRequest.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static CreateCertificateRequest form(CertificateKind kind, Long tourId, Long tripDateId, Integer amount, Integer people) {
        return new CreateCertificateRequest(" Алия ", "+996 555 12-34-56", " Мама ", kind, tourId, tripDateId, amount, people,
                "  С днём рождения! ");
    }

    private TripDate trip(long id, LocalDate date) {
        TripDate trip = new TripDate(tour, date, 18);
        ReflectionTestUtils.setField(trip, "id", id);
        when(tripDateRepository.findById(id)).thenReturn(Optional.of(trip));
        return trip;
    }

    @Test
    void amountCertificate_savesSumForOnePerson() {
        CertificateResponse r = service.create(form(CertificateKind.AMOUNT, 15L, null, 5000, 4));

        assertThat(r.amount()).isEqualTo(5000);
        assertThat(r.total()).isEqualTo(5000);
        assertThat(r.people()).isEqualTo(1);
        assertThat(r.tourId()).isNull(); // тур для сертификата на сумму не запоминаем
        assertThat(r.buyerName()).isEqualTo("Алия");
        assertThat(r.buyerPhone()).isEqualTo("+996555123456");
        assertThat(r.greeting()).isEqualTo("С днём рождения!");
        assertThat(r.status()).isEqualTo(CertificateStatus.NEW);
    }

    @Test
    void openDateCertificate_totalIsTourPriceTimesPeople() {
        CertificateResponse r = service.create(form(CertificateKind.TOUR_OPEN_DATE, 15L, null, null, 2));

        assertThat(r.tourName()).isEqualTo("Сары-Челек");
        assertThat(r.tourDays()).isEqualTo(3);
        assertThat(r.departureDate()).isNull();
        assertThat(r.total()).isEqualTo(2 * 8990);
    }

    @Test
    void datedCertificate_remembersDepartureDate() {
        trip(7L, TODAY.plusDays(20));

        CertificateResponse r = service.create(form(CertificateKind.TOUR_DATE, 15L, 7L, null, 1));

        assertThat(r.departureDate()).isEqualTo(TODAY.plusDays(20));
    }

    @Test
    void datedCertificate_pastDate_isRejected() {
        trip(7L, TODAY);

        assertThatThrownBy(() -> service.create(form(CertificateKind.TOUR_DATE, 15L, 7L, null, 1)))
                .isInstanceOf(BookingException.class);
        verify(certificateRepository, never()).save(any());
    }

    @Test
    void amountCertificate_withoutSum_isRejected() {
        assertThatThrownBy(() -> service.create(form(CertificateKind.AMOUNT, null, null, null, 1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void draftTour_isNotFound() {
        Tour draft = new Tour(new Organizer("Организатор", null, null), "Черновик", Country.KG, TourKind.ONE_DAY, 1,
                1000, null, null, null, List.of());
        ReflectionTestUtils.setField(draft, "published", false);
        when(tourRepository.findById(99L)).thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> service.create(form(CertificateKind.TOUR_OPEN_DATE, 99L, null, null, 1)))
                .hasMessage("Тур не найден");
    }

    @Test
    void tooManyRequestsFromOnePhone_areBlocked() {
        for (int i = 0; i < 5; i++) service.create(form(CertificateKind.AMOUNT, null, null, 5000, 1));

        assertThatThrownBy(() -> service.create(form(CertificateKind.AMOUNT, null, null, 5000, 1)))
                .isInstanceOf(TooManyAttemptsException.class);
    }
}
