package com.kettik.controller;

import com.kettik.dto.BookingEventResponse;
import com.kettik.dto.BookingResponse;
import com.kettik.dto.CancelTripRequest;
import com.kettik.dto.CancelTripResponse;
import com.kettik.dto.ManagerTripResponse;
import com.kettik.dto.ManagerSettingsResponse;
import com.kettik.dto.PaymentRequest;
import com.kettik.dto.ReportResponse;
import com.kettik.dto.TransferBookingRequest;
import com.kettik.dto.UpdateBookingRequest;
import com.kettik.entity.BookingStatus;
import com.kettik.service.BookingHistory;
import com.kettik.service.BookingService;
import com.kettik.service.ReportService;
import com.kettik.service.TripService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * API кабинета менеджера.
 * TODO (следующий этап): закрыть эти адреса логином через Spring Security.
 */
@RestController
@RequestMapping("/api/manager")
public class ManagerController {

    private final BookingService bookingService;
    private final TripService tripService;
    /** История броней (в тестах веб-слоя её нет – тогда отдаём пустой список). */
    private final ObjectProvider<BookingHistory> history;
    private final ObjectProvider<ReportService> reportService;

    /** Реквизиты для оплаты – подставляются в шаблон сообщения клиенту. Задаются переменной KETTIK_PAYMENT_DETAILS. */
    @Value("${kettik.payment.details:}")
    private String paymentDetails;

    public ManagerController(BookingService bookingService, TripService tripService,
                             ObjectProvider<BookingHistory> history, ObjectProvider<ReportService> reportService) {
        this.bookingService = bookingService;
        this.tripService = tripService;
        this.history = history;
        this.reportService = reportService;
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
    /** GET /api/manager/settings – что нужно кабинету: реквизиты для шаблонов сообщений. */
    @GetMapping("/settings")
    public ManagerSettingsResponse settings() {
        return new ManagerSettingsResponse(paymentDetails == null ? "" : paymentDetails.trim());
    }

    /** GET /api/manager/report?from=2026-12-01&to=2026-12-15 – отчёт за период (по умолчанию – за сегодня). */
    @GetMapping("/report")
    public ReportResponse report(@RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
        ReportService service = reportService.getIfAvailable();
        if (service == null) throw new IllegalStateException("Отчёт сейчас недоступен");
        return service.report(from, to);
    }

    /** GET /api/manager/bookings/5/history – кто и когда что делал с бронью. */
    @GetMapping("/bookings/{id}/history")
    public List<BookingEventResponse> history(@PathVariable Long id) {
        BookingHistory bookingHistory = history.getIfAvailable();
        return bookingHistory == null ? List.of() : bookingHistory.of(id);
    }

    @PatchMapping("/bookings/{id}")
    public BookingResponse updateBooking(@PathVariable Long id,
                                         @Valid @RequestBody UpdateBookingRequest request) {
        return bookingService.update(id, request);
    }

    /** POST /api/manager/bookings/7/transfer — перенести бронь с отменённого выезда на другую дату. */
    @PostMapping("/bookings/{id}/transfer")
    public BookingResponse transferBooking(@PathVariable Long id, @Valid @RequestBody TransferBookingRequest request) {
        return bookingService.transfer(id, request.tripDateId());
    }

    /** POST /api/manager/bookings/7/refund — возврат 100% по брони с отменённого выезда. */
    /** POST /api/manager/bookings/5/payments {"amount": 3000} — записать полученную оплату. */
    @PostMapping("/bookings/{id}/payments")
    public BookingResponse recordPayment(@PathVariable Long id, @Valid @RequestBody PaymentRequest request) {
        return bookingService.recordPayment(id, request.amount());
    }

    @PostMapping("/bookings/{id}/refund")
    public BookingResponse refundBooking(@PathVariable Long id) {
        return bookingService.refund(id);
    }

    // ---------- Выезды ----------

    /** GET /api/manager/trips?days=30 — выезды на ближайшие дни, с отметкой «требует решения». */
    @GetMapping("/trips")
    public List<ManagerTripResponse> getTrips(@RequestParam(defaultValue = "30") int days) {
        return tripService.upcoming(Math.max(1, Math.min(days, 120)));
    }

    /** POST /api/manager/trips/5/confirm — подтвердить выезд («едем»). */
    @PostMapping("/trips/{id}/confirm")
    public ManagerTripResponse confirmTrip(@PathVariable Long id) {
        return tripService.confirm(id);
    }

    /** POST /api/manager/trips/5/cancel — отменить выезд; в ответе — брони, клиентов которых нужно оповестить. */
    @PostMapping("/trips/{id}/cancel")
    public CancelTripResponse cancelTrip(@PathVariable Long id, @Valid @RequestBody CancelTripRequest request) {
        return tripService.cancel(id, request);
    }
}
