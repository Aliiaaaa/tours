package com.kettik.service;

import com.kettik.dto.ScheduleItemResponse;
import com.kettik.dto.TourDetailsResponse;
import com.kettik.dto.TourSummaryResponse;
import com.kettik.entity.Country;
import com.kettik.entity.Tour;
import com.kettik.entity.TourKind;
import com.kettik.entity.TripDate;
import com.kettik.entity.TripStatus;
import com.kettik.exception.NotFoundException;
import com.kettik.repository.TourRepository;
import com.kettik.repository.TripDateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Туры для клиентов: каталог, страница тура, расписание. Только опубликованные. Управление — в AdminTourService. */
@Service
@Transactional(readOnly = true)
public class TourService {

    private final TourRepository tourRepository;
    private final TripDateRepository tripDateRepository;
    private final Clock clock;

    public TourService(TourRepository tourRepository, TripDateRepository tripDateRepository, Clock clock) {
        this.tourRepository = tourRepository;
        this.tripDateRepository = tripDateRepository;
        this.clock = clock;
    }

    /** Каталог туров с фильтрами. У каждого тура показываем ближайшую дату со свободными местами. */
    public List<TourSummaryResponse> search(Country country, TourKind kind) {
        LocalDate today = LocalDate.now(clock);
        return tourRepository.search(country, kind, today).stream()
                .map(tour -> DtoMapper.toSummary(tour, nextAvailableDate(tour, today)))
                .toList();
    }

    public TourDetailsResponse getDetails(Long tourId) {
        Tour tour = findTour(tourId);
        if (!tour.isPublished()) {
            throw new NotFoundException("Тур с id " + tourId + " не найден"); // черновик клиентам не показываем
        }
        List<TripDate> dates = upcomingDates(tourId);
        if (!isVisible(tour, dates)) {
            // Выезды закончились — тур скрыт, пока админ не добавит новые даты. Брони и история клиентов остаются.
            throw new NotFoundException("Этот тур сейчас недоступен: ближайших выездов нет");
        }
        return DtoMapper.toDetails(tour, dates);
    }

    /**
     * Предпросмотр для админа: страница тура такой, какой её увидят клиенты, –
     * даже если тур ещё черновик или скрыт. Клиентам этот метод недоступен (только /api/admin).
     */
    public TourDetailsResponse preview(Long tourId) {
        return DtoMapper.toDetails(findTour(tourId), upcomingDates(tourId));
    }

    /** Что выезжает в выбранный день (для «Расписания на неделю»). */
    public List<ScheduleItemResponse> scheduleForDay(LocalDate date) {
        return tripDateRepository.findScheduleForDay(date).stream()
                .map(DtoMapper::toScheduleItem)
                .toList();
    }

    /** То же правило, что в TourRepository.search: «по запросу» видно всегда, остальным нужен будущий выезд. */
    static boolean isVisible(Tour tour, List<TripDate> upcomingDates) {
        return !tour.hasPrice() || upcomingDates.stream().anyMatch(d -> d.getStatus() != TripStatus.CANCELLED);
    }

    private Tour findTour(Long tourId) {
        return tourRepository.findById(tourId)
                .orElseThrow(() -> new NotFoundException("Тур с id " + tourId + " не найден"));
    }

    private List<TripDate> upcomingDates(Long tourId) {
        return tripDateRepository.findByTourIdAndDepartureDateGreaterThanEqualOrderByDepartureDateAsc(
                tourId, LocalDate.now(clock));
    }

    private Optional<TripDate> nextAvailableDate(Tour tour, LocalDate today) {
        return tripDateRepository
                .findByTourIdAndDepartureDateGreaterThanEqualOrderByDepartureDateAsc(tour.getId(), today)
                .stream()
                .filter(date -> date.getAvailableSeats() > 0)
                .findFirst();
    }
}
