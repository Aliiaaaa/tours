package com.kettik.service;

import com.kettik.dto.CreateTourRequest;
import com.kettik.dto.CreateTripDateRequest;
import com.kettik.dto.ScheduleItemResponse;
import com.kettik.dto.TourDetailsResponse;
import com.kettik.dto.TourSummaryResponse;
import com.kettik.dto.TripDateResponse;
import com.kettik.entity.Country;
import com.kettik.entity.Organizer;
import com.kettik.entity.Tour;
import com.kettik.entity.TourKind;
import com.kettik.entity.TripDate;
import com.kettik.exception.NotFoundException;
import com.kettik.repository.OrganizerRepository;
import com.kettik.repository.TourRepository;
import com.kettik.repository.TripDateRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Всё про туры и даты: каталог, страница тура, расписание, добавление туров. */
@Service
@Transactional(readOnly = true)
public class TourService {

    private final TourRepository tourRepository;
    private final TripDateRepository tripDateRepository;
    private final OrganizerRepository organizerRepository;
    private final Clock clock;
    private final String defaultOrganizerName;

    public TourService(TourRepository tourRepository,
                       TripDateRepository tripDateRepository,
                       OrganizerRepository organizerRepository,
                       Clock clock,
                       @Value("${kettik.default-organizer:Kettik}") String defaultOrganizerName) {
        this.tourRepository = tourRepository;
        this.tripDateRepository = tripDateRepository;
        this.organizerRepository = organizerRepository;
        this.clock = clock;
        this.defaultOrganizerName = defaultOrganizerName;
    }

    /** Каталог туров с фильтрами. У каждого тура показываем ближайшую дату со свободными местами. */
    public List<TourSummaryResponse> search(Country country, TourKind kind) {
        LocalDate today = LocalDate.now(clock);
        return tourRepository.search(country, kind).stream()
                .map(tour -> DtoMapper.toSummary(tour, nextAvailableDate(tour, today)))
                .toList();
    }

    public TourDetailsResponse getDetails(Long tourId) {
        Tour tour = findTour(tourId);
        List<TripDate> dates = upcomingDates(tourId);
        return DtoMapper.toDetails(tour, dates);
    }

    /** Что выезжает в выбранный день (для «Расписания на неделю»). */
    public List<ScheduleItemResponse> scheduleForDay(LocalDate date) {
        return tripDateRepository.findScheduleForDay(date).stream()
                .map(DtoMapper::toScheduleItem)
                .toList();
    }

    @Transactional
    public TourDetailsResponse createTour(CreateTourRequest request) {
        if (request.price() != null && request.oldPrice() != null && request.oldPrice() <= request.price()) {
            throw new IllegalArgumentException("Старая цена должна быть больше текущей");
        }
        Organizer organizer = organizerRepository.findByName(defaultOrganizerName)
                .orElseThrow(() -> new NotFoundException("Организатор " + defaultOrganizerName + " не найден"));

        Tour tour = new Tour(
                organizer,
                request.name().trim(),
                request.country(),
                request.kind(),
                request.durationDays(),
                request.price(),
                request.oldPrice(),
                request.place(),
                request.description(),
                request.included());
        Tour saved = tourRepository.save(tour);
        return DtoMapper.toDetails(saved, List.of());
    }

    @Transactional
    public TripDateResponse addTripDate(Long tourId, CreateTripDateRequest request) {
        Tour tour = findTour(tourId);
        if (tripDateRepository.existsByTourIdAndDepartureDate(tourId, request.departureDate())) {
            throw new IllegalArgumentException("У этого тура уже есть выезд на " + request.departureDate());
        }
        TripDate saved = tripDateRepository.save(new TripDate(tour, request.departureDate(), request.capacity()));
        return DtoMapper.toResponse(saved);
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
