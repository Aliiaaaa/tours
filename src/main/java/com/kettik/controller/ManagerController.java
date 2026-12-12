package com.kettik.controller;

import com.kettik.dto.BookingResponse;
import com.kettik.dto.CreateTourRequest;
import com.kettik.dto.CreateTripDateRequest;
import com.kettik.dto.TourDetailsResponse;
import com.kettik.dto.TripDateResponse;
import com.kettik.dto.UpdateBookingRequest;
import com.kettik.entity.BookingStatus;
import com.kettik.service.BookingService;
import com.kettik.service.TourService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * API кабинета менеджера.
 * TODO (следующий этап): закрыть эти адреса логином через Spring Security.
 */
@RestController
@RequestMapping("/api/manager")
public class ManagerController {

    private final BookingService bookingService;
    private final TourService tourService;

    public ManagerController(BookingService bookingService, TourService tourService) {
        this.bookingService = bookingService;
        this.tourService = tourService;
    }

    /** GET /api/manager/bookings?status=NEW — список заявок (фильтр необязателен). */
    @GetMapping("/bookings")
    public List<BookingResponse> getBookings(@RequestParam(required = false) BookingStatus status) {
        return bookingService.list(status);
    }

    @GetMapping("/bookings/{id}")
    public BookingResponse getBooking(@PathVariable Long id) {
        return bookingService.get(id);
    }

    /** PATCH /api/manager/bookings/7 — сменить статус и/или заметку. */
    @PatchMapping("/bookings/{id}")
    public BookingResponse updateBooking(@PathVariable Long id,
                                         @Valid @RequestBody UpdateBookingRequest request) {
        return bookingService.update(id, request);
    }

    /** POST /api/manager/tours — добавить тур. */
    @PostMapping("/tours")
    @ResponseStatus(HttpStatus.CREATED)
    public TourDetailsResponse createTour(@Valid @RequestBody CreateTourRequest request) {
        return tourService.createTour(request);
    }

    /** POST /api/manager/tours/5/dates — добавить дату выезда к туру. */
    @PostMapping("/tours/{tourId}/dates")
    @ResponseStatus(HttpStatus.CREATED)
    public TripDateResponse addTripDate(@PathVariable Long tourId,
                                        @Valid @RequestBody CreateTripDateRequest request) {
        return tourService.addTripDate(tourId, request);
    }
}
