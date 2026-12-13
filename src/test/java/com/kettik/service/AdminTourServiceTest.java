package com.kettik.service;

import com.kettik.dto.AdminTourResponse;
import com.kettik.dto.CreateTourRequest;
import com.kettik.dto.ScheduleRequest;
import com.kettik.dto.ScheduleResult;
import com.kettik.entity.Country;
import com.kettik.entity.Organizer;
import com.kettik.entity.Tour;
import com.kettik.entity.TourKind;
import com.kettik.entity.TripDate;
import com.kettik.exception.BookingException;
import com.kettik.repository.BookingRepository;
import com.kettik.repository.OrganizerRepository;
import com.kettik.repository.TourRepository;
import com.kettik.repository.TripDateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminTourServiceTest {

    private static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");
    private static final LocalDate TODAY = LocalDate.of(2027, 3, 1); // понедельник

    @Mock private TourRepository tourRepository;
    @Mock private TripDateRepository tripDateRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private OrganizerRepository organizerRepository;
    @Mock private PhotoStorage photoStorage;

    private AdminTourService service;
    private Tour tour;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay(BISHKEK).toInstant(), BISHKEK);
        service = new AdminTourService(tourRepository, tripDateRepository, bookingRepository, organizerRepository,
                photoStorage, clock, "Kettik");
        tour = new Tour(new Organizer("Kettik", null, null), "Ала-Арча", Country.KG, TourKind.ONE_DAY, 1, 1100, null,
                null, null, List.of());
        ReflectionTestUtils.setField(tour, "id", 1L);
        lenient().when(tourRepository.findById(1L)).thenReturn(Optional.of(tour));
        lenient().when(tripDateRepository.findByTourIdAndDepartureDateGreaterThanEqualOrderByDepartureDateAsc(anyLong(), any()))
                .thenReturn(List.of());
    }

    private static CreateTourRequest form(Integer price, Integer oldPrice) {
        return new CreateTourRequest("  Сон-Куль ", Country.KG, TourKind.MULTI_DAY, 2, price, oldPrice, " Нарын ", "",
                List.of("Трансфер", " ", "Трансфер", "Юрты"), false, 6);
    }

    @Test
    void create_isDraft_andCleansInput() {
        when(organizerRepository.findByName("Kettik")).thenReturn(Optional.of(new Organizer("Kettik", null, null)));
        when(tourRepository.save(any(Tour.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminTourResponse created = service.create(form(9500, null));

        assertThat(created.published()).isFalse();
        assertThat(created.name()).isEqualTo("Сон-Куль");
        assertThat(created.place()).isEqualTo("Нарын");
        assertThat(created.description()).isNull();
        assertThat(created.included()).containsExactly("Трансфер", "Юрты");
        assertThat(created.minGroupSize()).isEqualTo(6);
    }

    @Test
    void create_oldPriceWithoutPrice_isRejected() {
        assertThatThrownBy(() -> service.create(form(null, 12000))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void publishAndUnpublish() {
        assertThat(service.publish(1L).published()).isTrue();
        assertThat(service.unpublish(1L).published()).isFalse();
    }

    @Test
    void schedule_createsOnlyChosenWeekdays_andSkipsExisting() {
        // 1–14 марта 2027: субботы 6 и 13, воскресенья 7 и 14. 6 марта уже есть.
        when(tripDateRepository.existsByTourIdAndDepartureDate(eq(1L), any()))
                .thenAnswer(inv -> inv.getArgument(1).equals(LocalDate.of(2027, 3, 6)));

        ScheduleResult result = service.addSchedule(1L, new ScheduleRequest(TODAY, TODAY.plusDays(13),
                Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), 18));

        assertThat(result.created()).containsExactly(
                LocalDate.of(2027, 3, 7), LocalDate.of(2027, 3, 13), LocalDate.of(2027, 3, 14));
        assertThat(result.skipped()).isEqualTo(1);
        ArgumentCaptor<TripDate> saved = ArgumentCaptor.forClass(TripDate.class);
        verify(tripDateRepository, times(3)).save(saved.capture());
        assertThat(saved.getAllValues()).allMatch(d -> d.getCapacity() == 18);
    }

    @Test
    void schedule_inThePastOrTooLong_isRejected() {
        Set<DayOfWeek> days = Set.of(DayOfWeek.SATURDAY);
        assertThatThrownBy(() -> service.addSchedule(1L, new ScheduleRequest(TODAY.minusDays(1), TODAY.plusDays(5), days, 18)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.addSchedule(1L, new ScheduleRequest(TODAY, TODAY.plusDays(120), days, 18)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void delete_tourWithBookings_isRejected() {
        when(bookingRepository.existsByTripDate_Tour_Id(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(BookingException.class)
                .hasMessageContaining("Скройте");
        verify(tourRepository, never()).delete(any());
    }

    @Test
    void delete_tourWithoutBookings_removesPhotosToo() {
        tour.addPhoto("11111111-1111-1111-1111-111111111111.jpg");
        when(bookingRepository.existsByTripDate_Tour_Id(1L)).thenReturn(false);
        when(tripDateRepository.findByTourId(1L)).thenReturn(List.of());

        service.delete(1L);

        verify(tourRepository).delete(tour);
        verify(photoStorage).delete("11111111-1111-1111-1111-111111111111.jpg");
    }

    @Test
    void deleteDate_withBookings_isRejected() {
        TripDate date = new TripDate(tour, TODAY.plusDays(5), 18);
        when(tripDateRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(date));
        when(bookingRepository.existsByTripDateId(7L)).thenReturn(true);

        assertThatThrownBy(() -> service.deleteDate(7L)).isInstanceOf(BookingException.class);
        verify(tripDateRepository, never()).delete(any());
    }

    @Test
    void changeCapacity_belowBooked_isRejected() {
        TripDate date = new TripDate(tour, TODAY.plusDays(5), 18);
        date.reserveSeats(10);
        when(tripDateRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(date));

        assertThatThrownBy(() -> service.changeCapacity(7L, 8))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("10");
    }

    @Test
    void makeCover_movesPhotoFirst() {
        tour.addPhoto("a.jpg");
        tour.addPhoto("b.jpg");

        AdminTourResponse response = service.makeCover(1L, "b.jpg");

        assertThat(response.photos()).extracting(p -> p.name()).containsExactly("b.jpg", "a.jpg");
        assertThat(response.photos().get(0).url()).isEqualTo("/uploads/b.jpg");
    }
}
