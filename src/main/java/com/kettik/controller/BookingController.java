package com.kettik.controller;

import com.kettik.dto.BookingResponse;
import com.kettik.dto.CreateBookingRequest;
import com.kettik.security.SessionSignIn;
import com.kettik.service.BookingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Клиент оформляет бронь. */
@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    /**
     * POST /api/bookings — создать бронь. Только после входа клиента (Telegram или Google), см. SecurityConfig.
     * Бронь сохраняется в аккаунте, а клиенту приходит уведомление в Telegram. Ответ 201 Created.
     * Свои брони клиент смотрит в GET /api/account/bookings.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse create(@Valid @RequestBody CreateBookingRequest request, Authentication authentication) {
        return bookingService.create(request, SessionSignIn.customerId(authentication));
    }
}
