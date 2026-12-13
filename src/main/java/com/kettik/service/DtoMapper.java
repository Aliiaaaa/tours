package com.kettik.service;

import com.kettik.dto.BookingResponse;
import com.kettik.dto.ManagerTripResponse;
import com.kettik.dto.ScheduleItemResponse;
import com.kettik.dto.TourDetailsResponse;
import com.kettik.dto.TourSummaryResponse;
import com.kettik.dto.TripDateResponse;
import com.kettik.entity.Booking;
import com.kettik.entity.Tour;
import com.kettik.entity.TripDate;

import java.time.LocalDate;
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
                date.getAvailableSeats(),
                date.getStatus(),
                date.getPeopleToGo(),
                date.getCancelReason());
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
                nextDate.map(TripDate::getAvailableSeats).orElse(null),
                tour.getPhotos().isEmpty() ? null : photoUrl(tour.getPhotos().get(0)));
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
                dates.stream().map(DtoMapper::toResponse).toList(),
                tour.isGuaranteedDeparture(),
                tour.getMinGroupSize(),
                tour.getPhotos().stream().map(DtoMapper::photoUrl).toList());
    }

    /** Адрес, по которому браузер получит фото. */
    static String photoUrl(String fileName) {
        return "/uploads/" + fileName;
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
                date.getAvailableSeats(),
                date.getStatus(),
                date.getPeopleToGo());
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
                booking.getCreatedAt(),
                date.getStatus(),
                date.getCancelReason(),
                date.getCancelNote(),
                booking.wasPaidBeforeTripCancel());
    }

    static ManagerTripResponse toManagerTrip(TripDate date, long activeBookings, boolean needsDecision, LocalDate decisionDeadline) {
        Tour tour = date.getTour();
        return new ManagerTripResponse(
                date.getId(),
                tour.getId(),
                tour.getName(),
                tour.getCountry(),
                date.getDepartureDate(),
                date.getCapacity(),
                date.getBookedSeats(),
                tour.getMinGroupSize(),
                tour.isGuaranteedDeparture(),
                date.getStatus(),
                date.getCancelReason(),
                date.getCancelNote(),
                activeBookings,
                needsDecision,
                decisionDeadline);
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
