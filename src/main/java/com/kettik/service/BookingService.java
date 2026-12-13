package com.kettik.service;

import com.kettik.dto.BookingResponse;
import com.kettik.dto.CreateBookingRequest;
import com.kettik.dto.UpdateBookingRequest;
import com.kettik.entity.Booking;
import com.kettik.entity.BookingStatus;
import com.kettik.entity.Customer;
import com.kettik.entity.Tour;
import com.kettik.entity.TripDate;
import com.kettik.exception.BookingException;
import com.kettik.exception.NotFoundException;
import com.kettik.repository.BookingRepository;
import com.kettik.repository.TripDateRepository;
import com.kettik.telegram.ClientMessages;
import com.kettik.telegram.TelegramNotifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

/**
 * Главная бизнес-логика проекта: бронь мест.
 * Правила:
 *  1. нельзя забронировать прошедшую дату;
 *  2. нельзя забронировать тур с ценой «по запросу» (только через менеджера);
 *  3. нельзя забронировать больше мест, чем осталось;
 *  4. при отмене брони места возвращаются в продажу;
 *  5. отменённую бронь нельзя «оживить» — нужно создать новую;
 *  6. на отменённый выезд забронировать нельзя;
 *  7. если турфирма отменила выезд — бронь можно только перенести на другую дату того же тура
 *     или оформить возврат 100%.
 */
@Service
@Transactional(readOnly = true)
public class BookingService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final BookingRepository bookingRepository;
    private final TripDateRepository tripDateRepository;
    private final Clock clock;
    private final CustomerService customerService;
    private final TelegramNotifier notifier;

    public BookingService(BookingRepository bookingRepository,
                          TripDateRepository tripDateRepository,
                          Clock clock,
                          CustomerService customerService,
                          TelegramNotifier notifier) {
        this.bookingRepository = bookingRepository;
        this.tripDateRepository = tripDateRepository;
        this.clock = clock;
        this.customerService = customerService;
        this.notifier = notifier;
    }

    /** Бронь без аккаунта (используется в тестах и для старых сценариев). */
    @Transactional
    public BookingResponse create(CreateBookingRequest request) {
        return create(request, null);
    }

    /** Бронь от клиента с аккаунтом: бронь привязываем к аккаунту и пишем ему в Telegram. */
    @Transactional
    public BookingResponse create(CreateBookingRequest request, Long customerId) {
        // Берём дату с блокировкой, чтобы два человека не заняли одно и то же место.
        TripDate tripDate = tripDateRepository.findByIdForUpdate(request.tripDateId())
                .orElseThrow(() -> new NotFoundException("Дата выезда не найдена"));
        Tour tour = tripDate.getTour();

        if (!tour.isPublished()) {
            throw new BookingException("Этот тур снят с продажи");
        }
        if (tripDate.isCancelled()) {
            throw new BookingException("Этот выезд отменён — выберите другую дату");
        }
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
        Booking saved = bookingRepository.save(booking);
        if (customerId != null) {
            Customer customer = customerService.find(customerId);
            saved.attachTo(customer);
            customerService.rememberPhoneFromBooking(customer, request.phone());
            notifier.notify(customer, ClientMessages.bookingCreated(saved));
        }
        return DtoMapper.toResponse(saved);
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

        if (booking.getStatus() == BookingStatus.TRIP_CANCELLED || booking.getStatus() == BookingStatus.REFUNDED) {
            throw new BookingException("Выезд по этой брони отменён — используйте перенос или возврат");
        }
        if (newStatus == BookingStatus.TRIP_CANCELLED || newStatus == BookingStatus.REFUNDED) {
            throw new IllegalArgumentException("Этот статус ставится только через отмену выезда");
        }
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

    /**
     * Перенос брони с отменённого выезда на другую дату того же тура.
     * Места на новой дате занимаются, прежний статус брони возвращается (оплаченная остаётся оплаченной).
     */
    @Transactional
    public BookingResponse transfer(Long bookingId, Long newTripDateId) {
        Booking booking = findBooking(bookingId);
        if (booking.getStatus() != BookingStatus.TRIP_CANCELLED) {
            throw new BookingException("Перенести можно только бронь с отменённого выезда");
        }
        TripDate oldDate = booking.getTripDate();
        TripDate newDate = tripDateRepository.findByIdForUpdate(newTripDateId)
                .orElseThrow(() -> new NotFoundException("Дата выезда не найдена"));

        if (!Objects.equals(newDate.getTour().getId(), oldDate.getTour().getId())) {
            throw new BookingException("Перенести можно только на другую дату этого же тура");
        }
        if (newDate.isCancelled()) {
            throw new BookingException("Этот выезд тоже отменён — выберите другую дату");
        }
        if (newDate.getDepartureDate().isBefore(LocalDate.now(clock))) {
            throw new BookingException("Эта дата уже прошла");
        }
        if (booking.getPeople() > newDate.getAvailableSeats()) {
            throw new BookingException("На эту дату осталось мест: " + newDate.getAvailableSeats());
        }

        newDate.reserveSeats(booking.getPeople());
        booking.transferTo(newDate);
        booking.setManagerNote(appendNote(booking.getManagerNote(),
                "Перенесено с " + oldDate.getDepartureDate().format(DAY) + " (выезд отменён)"));
        return DtoMapper.toResponse(booking);
    }

    /** Возврат 100% после отмены выезда турфирмой. */
    @Transactional
    public BookingResponse refund(Long bookingId) {
        Booking booking = findBooking(bookingId);
        if (booking.getStatus() != BookingStatus.TRIP_CANCELLED) {
            throw new BookingException("Возврат оформляется только по брони с отменённого выезда");
        }
        booking.markRefunded();
        String note = booking.wasPaidBeforeTripCancel()
                ? "Возврат 100%: " + booking.getTotalPrice() + " сом"
                : "Бронь закрыта, оплаты не было";
        booking.setManagerNote(appendNote(booking.getManagerNote(), note));
        return DtoMapper.toResponse(booking);
    }

    private static String appendNote(String current, String addition) {
        return current == null || current.isBlank() ? addition : current + ". " + addition;
    }

    private Booking findBooking(Long bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new NotFoundException("Бронь с id " + bookingId + " не найдена"));
    }
}
