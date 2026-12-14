package com.kettik.service;

import com.kettik.entity.CancelReason;
import com.kettik.entity.Country;
import com.kettik.entity.Organizer;
import com.kettik.entity.Tour;
import com.kettik.entity.TourKind;
import com.kettik.entity.TripDate;
import com.kettik.exception.NotFoundException;
import com.kettik.repository.TourRepository;
import com.kettik.repository.TripDateRepository;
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
import static org.mockito.Mockito.when;

/** Тур, у которого закончились выезды, клиентам не показываем. */
@ExtendWith(MockitoExtension.class)
class TourServiceTest {

    private static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);

    @Mock private TourRepository tourRepository;
    @Mock private TripDateRepository tripDateRepository;

    private TourService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay(BISHKEK).toInstant(), BISHKEK);
        service = new TourService(tourRepository, tripDateRepository, clock);
    }

    private Tour tour(Integer price) {
        Tour tour = new Tour(new Organizer("Kettik", null, null), "Ташкент-Самарканд-Бухара", Country.UZ,
                TourKind.MULTI_DAY, 3, price, null, null, null, List.of());
        ReflectionTestUtils.setField(tour, "id", 5L);
        when(tourRepository.findById(5L)).thenReturn(Optional.of(tour));
        return tour;
    }

    @Test
    void tourWithoutFutureDates_isHidden() {
        tour(25000);
        when(tripDateRepository.findByTourIdAndDepartureDateGreaterThanEqualOrderByDepartureDateAsc(5L, TODAY))
                .thenReturn(List.of()); // последний выезд был 27 ноября

        assertThatThrownBy(() -> service.getDetails(5L))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("недоступен");
    }

    @Test
    void tourWithOnlyCancelledFutureDates_isHidden() {
        Tour tour = tour(25000);
        TripDate cancelled = new TripDate(tour, TODAY.plusDays(10), 18);
        cancelled.cancel(CancelReason.WEATHER, null);
        when(tripDateRepository.findByTourIdAndDepartureDateGreaterThanEqualOrderByDepartureDateAsc(5L, TODAY))
                .thenReturn(List.of(cancelled));

        assertThatThrownBy(() -> service.getDetails(5L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void tourWithFutureDate_isShown() {
        Tour tour = tour(25000);
        when(tripDateRepository.findByTourIdAndDepartureDateGreaterThanEqualOrderByDepartureDateAsc(5L, TODAY))
                .thenReturn(List.of(new TripDate(tour, TODAY.plusDays(20), 18)));

        assertThat(service.getDetails(5L).dates()).hasSize(1);
    }

    @Test
    void priceOnRequestTour_isShownEvenWithoutDates() {
        tour(null);
        when(tripDateRepository.findByTourIdAndDepartureDateGreaterThanEqualOrderByDepartureDateAsc(5L, TODAY))
                .thenReturn(List.of());

        assertThat(service.getDetails(5L).dates()).isEmpty();
    }

    @Test
    void draftTour_isHiddenFromClients_butAdminCanPreviewIt() {
        Tour tour = tour(25000);
        tour.unpublish(); // черновик
        when(tripDateRepository.findByTourIdAndDepartureDateGreaterThanEqualOrderByDepartureDateAsc(5L, TODAY))
                .thenReturn(List.of(new TripDate(tour, TODAY.plusDays(5), 18)));

        assertThat(service.preview(5L).name()).isEqualTo("Ташкент-Самарканд-Бухара");
        assertThatThrownBy(() -> service.getDetails(5L)).isInstanceOf(NotFoundException.class);
    }
}
