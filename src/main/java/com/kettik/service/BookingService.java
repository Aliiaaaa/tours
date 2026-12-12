package com.kettik.service;

import com.kettik.dto.BookingResponse;
import com.kettik.dto.CreateBookingRequest;
import com.kettik.dto.UpdateBookingRequest;
import com.kettik.entity.Booking;
import com.kettik.entity.BookingStatus;
import com.kettik.entity.Tour;
import com.kettik.entity.TripDate;
import com.kettik.exception.BookingException;
import com.kettik.exception.NotFoundException;
import com.kettik.repository.BookingRepository;
import com.kettik.repository.TripDateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/**
 * Главная бизнес-логика проекта: бронь мест.
 * Правила:
 *  1. нельзя забронировать прошедшую дату;
 *  2. нельзя забронировать тур с ценой «по запросу» (только через менеджера);
 *  3. нельзя забронировать больше мест, чем осталось;
 *  4. при отмене брони места возвращаются в продажу;
 *  5. отменённую бронь нельзя «оживить» — нужно создать новую.
 */
@Service
@Transactional(readOnly = true)
public class BookingService {

    private final BookingRepository bookingRepository;
    private final TripDateRepository tripDateRepository;
    private final Clock clock;

    public BookingService(BookingRepository bookingRepository,
                          TripDateRepository tripDateRepository,
                          Clock clock) {
        this.bookingRepository = bookingRepository;
        this.tripDateRepository = tripDateRepository;
        this.clock = clock;
    }

    @Transactional
    public BookingResponse create(CreateBookingRequest request) {
        // Берём дату с блокировкой, чтобы два человека не заняли одно и то же место.
        TripDate tripDate = tripDateRepository.findByIdForUpdate(request.tripDateId())
                .orElseThrow(() -> new NotFoundException("Дата выезда не найдена"));
        Tour tour = tripDate.getTour();

        if (tripDate.getDepartureDate().isBefore(LocalDate.now(clock))) {
            throw new BookingException("Эта дата уже прошла");
        }
        if (!tour.hasPrice()) {
            throw new BookingException("Цена этого тура по запросу — напишите менеджеру в WhatsApp");
        }
        int available = tripDate.getAvailableSeats();
        if (request.people() > available) {
            String message = available == 0
                    ? "На эту дату мест нет"
                    : "На эту дату осталось мест: " + available;
            throw new BookingException(message);
        }

        tripDate.reserveSeats(request.people());
        Booking booking = new Booking(
                tripDate,
                request.customerName().trim(),
                request.phone().trim(),
                request.people(),
                tour.getPrice());
        return DtoMapper.toResponse(bookingRepository.save(booking));
    }

    /**
     * «Мои брони» для клиента без регистрации.
     * Браузер хранит номера своих броней, а сервер отдаёт только те,
     * у которых совпадает телефон — так чужую бронь по номеру не подсмотреть.
     */
    public List<BookingResponse> findMine(List<Long> ids, String phone) {
        if (ids == null || ids.isEmpty() || phone == null || phone.isBlank()) {
            return List.of();
        }
        if (ids.size() > 50) {
            throw new IllegalArgumentException("Слишком много броней в одном запросе");
        }
        String digits = onlyDigits(phone);
        return bookingRepository.findAllById(ids).stream()
                .filter(b -> onlyDigits(b.getPhone()).equals(digits))
                .sorted(Comparator.comparing(Booking::getCreatedAt).reversed())
                .map(DtoMapper::toResponse)
                .toList();
    }

    public BookingResponse get(Long bookingId) {
        return DtoMapper.toResponse(findBooking(bookingId));
    }

    /** Список броней для менеджера. status = null — все брони. */
    public List<BookingResponse> list(BookingStatus status) {
        List<Booking> bookings = status == null
                ? bookingRepository.findAllByOrderByCreatedAtDesc()
                : bookingRepository.findByStatusOrderByCreatedAtDesc(status);
        return bookings.stream().map(DtoMapper::toResponse).toList();
    }

    @Transactional
    public BookingResponse update(Long bookingId, UpdateBookingRequest request) {
        Booking booking = findBooking(bookingId);
        BookingStatus newStatus = request.status();

        if (booking.isCancelled() && newStatus != BookingStatus.CANCELLED) {
            throw new BookingException("Отменённую бронь нельзя восстановить — создайте новую");
        }
        if (newStatus == BookingStatus.CANCELLED && !booking.isCancelled()) {
            TripDate tripDate = tripDateRepository.findByIdForUpdate(booking.getTripDate().getId())
                    .orElseThrow(() -> new NotFoundException("Дата выезда не найдена"));
            tripDate.releaseSeats(booking.getPeople());
        }

        booking.setStatus(newStatus);
        if (request.managerNote() != null) {
            booking.setManagerNote(request.managerNote().trim());
        }
        return DtoMapper.toResponse(booking);
    }

    private static String onlyDigits(String value) {
        return value == null ? "" : value.replaceAll("\\D", "");
    }

    private Booking findBooking(Long bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new NotFoundException("Бронь с id " + bookingId + " не найдена"));
    }
}
