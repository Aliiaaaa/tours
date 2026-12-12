package com.kettik.service;

import com.kettik.dto.BookingResponse;
import com.kettik.dto.ScheduleItemResponse;
import com.kettik.dto.TourDetailsResponse;
import com.kettik.dto.TourSummaryResponse;
import com.kettik.dto.TripDateResponse;
import com.kettik.entity.Booking;
import com.kettik.entity.Tour;
import com.kettik.entity.TripDate;

import java.util.List;
import java.util.Optional;

/**
 * Превращает сущности базы в DTO для ответа.
 * Сущности наружу не отдаём: так API не зависит от устройства таблиц.
 */
final class DtoMapper {

    private DtoMapper() {
    }

    static TripDateResponse toResponse(TripDate date) {
        return new TripDateResponse(
                date.getId(),
                date.getDepartureDate(),
                date.getCapacity(),
                date.getAvailableSeats());
    }

    static TourSummaryResponse toSummary(Tour tour, Optional<TripDate> nextDate) {
        return new TourSummaryResponse(
                tour.getId(),
                tour.getName(),
                tour.getCountry(),
                tour.getKind(),
                tour.getDurationDays(),
                tour.getPrice(),
                tour.getOldPrice(),
                discountPercent(tour),
                tour.getOrganizer().getName(),
                nextDate.map(TripDate::getDepartureDate).orElse(null),
                nextDate.map(TripDate::getAvailableSeats).orElse(null));
    }

    static TourDetailsResponse toDetails(Tour tour, List<TripDate> dates) {
        return new TourDetailsResponse(
                tour.getId(),
                tour.getName(),
                tour.getCountry(),
                tour.getKind(),
                tour.getDurationDays(),
                tour.getPrice(),
                tour.getOldPrice(),
                tour.getPlace(),
                tour.getDescription(),
                List.copyOf(tour.getIncluded()),
                tour.getOrganizer().getName(),
                tour.getOrganizer().getPhone(),
                dates.stream().map(DtoMapper::toResponse).toList());
    }

    static ScheduleItemResponse toScheduleItem(TripDate date) {
        Tour tour = date.getTour();
        return new ScheduleItemResponse(
                date.getId(),
                tour.getId(),
                tour.getName(),
                tour.getCountry(),
                tour.getKind(),
                tour.getPrice(),
                date.getAvailableSeats());
    }

    static BookingResponse toResponse(Booking booking) {
        TripDate date = booking.getTripDate();
        Tour tour = date.getTour();
        return new BookingResponse(
                booking.getId(),
                tour.getId(),
                tour.getName(),
                date.getDepartureDate(),
                booking.getCustomerName(),
                booking.getPhone(),
                booking.getPeople(),
                booking.getPricePerPerson(),
                booking.getTotalPrice(),
                booking.getStatus(),
                booking.getManagerNote(),
                booking.getCreatedAt());
    }

    private static Integer discountPercent(Tour tour) {
        Integer price = tour.getPrice();
        Integer oldPrice = tour.getOldPrice();
        if (price == null || oldPrice == null || oldPrice <= price) {
            return null;
        }
        return (int) Math.round((1 - (double) price / oldPrice) * 100);
    }
}
