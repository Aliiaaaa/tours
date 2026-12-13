package com.kettik.ai;

import com.kettik.entity.Country;
import com.kettik.entity.Tour;
import com.kettik.entity.TripDate;
import com.kettik.entity.TripStatus;
import com.kettik.repository.TourRepository;
import com.kettik.repository.TripDateRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Собирает «шпаргалку» для модели: все туры, цены и ближайшие даты со свободными местами.
 * Модель знает о турах ТОЛЬКО то, что написано здесь, — поэтому она не выдумает тур или цену.
 *
 * Отдельный класс, чтобы чтение из базы шло в своей короткой транзакции,
 * а долгий запрос к модели — уже без открытого соединения с базой.
 */
@Component
public class AssistantCatalog {

    static final int DAYS_AHEAD = 60;
    private static final int MAX_DATES_PER_TOUR = 6;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final Map<Country, String> COUNTRY = Map.of(
            Country.KG, "Кыргызстан", Country.KZ, "Казахстан", Country.UZ, "Узбекистан");

    /** Текст каталога и множество id туров, которые в нём есть. */
    public record Catalog(String text, Set<Long> tourIds) {
    }

    private final TourRepository tourRepository;
    private final TripDateRepository tripDateRepository;

    public AssistantCatalog(TourRepository tourRepository, TripDateRepository tripDateRepository) {
        this.tourRepository = tourRepository;
        this.tripDateRepository = tripDateRepository;
    }

    @Transactional(readOnly = true)
    public Catalog build(LocalDate today) {
        // Даты выезда на ближайшие 2 месяца, сгруппированные по туру
        Map<Long, List<TripDate>> datesByTour = tripDateRepository
                .findUpcomingWithTours(today, today.plusDays(DAYS_AHEAD)).stream()
                .collect(Collectors.groupingBy(d -> d.getTour().getId(), LinkedHashMap::new, Collectors.toList()));

        StringBuilder text = new StringBuilder();
        List<Tour> tours = tourRepository.findVisible(today); // черновики и туры без будущих дат помощник не видит
        for (Tour tour : tours) {
            text.append("- id=").append(tour.getId())
                    .append(" | ").append(tour.getName())
                    .append(" | ").append(COUNTRY.get(tour.getCountry()))
                    .append(" | ").append(tour.getDurationDays() == 1 ? "однодневный" : tour.getDurationDays() + " дн.")
                    .append(" | ").append(tour.hasPrice() ? tour.getPrice() + " сом за человека" : "цена по запросу у менеджера");
            if (tour.getPlace() != null) text.append(" | ").append(tour.getPlace());
            if (!tour.getIncluded().isEmpty()) text.append(" | входит: ").append(String.join(", ", tour.getIncluded()));
            if (tour.getDescription() != null) text.append(" | ").append(tour.getDescription());

            List<TripDate> dates = datesByTour.getOrDefault(tour.getId(), List.of());
            String freeDates = dates.stream()
                    .filter(d -> d.getAvailableSeats() > 0)
                    .limit(MAX_DATES_PER_TOUR)
                    .map(d -> d.getDepartureDate().format(DAY) + " (" + d.getAvailableSeats() + " мест, " + statusText(d) + ")")
                    .collect(Collectors.joining(", "));
            text.append(tour.isGuaranteedDeparture() ? " | фиксированные даты" : " | выезд под набор группы, минимум " + tour.getMinGroupSize() + " чел.");
            text.append(" | даты: ").append(freeDates.isEmpty() ? "нет свободных дат, только по запросу" : freeDates);
            text.append('\n');
        }

        Set<Long> ids = tours.stream().map(Tour::getId).collect(Collectors.toSet());
        return new Catalog(text.toString(), ids);
    }

    private static String statusText(TripDate date) {
        if (date.getStatus() == TripStatus.CONFIRMED) return "выезд подтверждён";
        return "набор группы, нужно ещё " + date.getPeopleToGo() + " чел.";
    }
}
