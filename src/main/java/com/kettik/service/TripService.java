package com.kettik.service;

import com.kettik.dto.BookingResponse;
import com.kettik.dto.CancelTripRequest;
import com.kettik.dto.CancelTripResponse;
import com.kettik.dto.ManagerTripResponse;
import com.kettik.entity.Booking;
import com.kettik.entity.BookingEventType;
import com.kettik.entity.BookingStatus;
import com.kettik.entity.CancelReason;
import com.kettik.entity.TripDate;
import com.kettik.entity.TripStatus;
import com.kettik.exception.NotFoundException;
import com.kettik.repository.BookingRepository;
import com.kettik.repository.TripDateRepository;
import com.kettik.telegram.ClientMessages;
import com.kettik.telegram.TelegramNotifier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Управление выездами для менеджера.
 *
 * Правила (как в турфирме):
 *  - гарантированные выезды (фиксированные даты, например Узбекистан) едут при любом наборе;
 *  - выезды «под набор» (туры по Кыргызстану) подтверждаются, когда набирается минимум группы;
 *  - если минимум не набран, а до выезда осталось 5 дней или меньше, — выезд «требует решения»:
 *    клиентов нужно предупредить заранее;
 *  - при отмене все «живые» брони получают статус TRIP_CANCELLED: клиенту предлагают
 *    перенос на другую дату или возврат 100% (см. BookingService.transfer / refund).
 */
@Service
@Transactional(readOnly = true)
public class TripService {

    static final Set<BookingStatus> ACTIVE = EnumSet.of(BookingStatus.NEW, BookingStatus.CONFIRMED,
            BookingStatus.PREPAID, BookingStatus.PAID);

    private final TripDateRepository tripDateRepository;
    private final BookingRepository bookingRepository;
    private final Clock clock;
    private final int decisionDays;
    private final TelegramNotifier notifier;

    public TripService(TripDateRepository tripDateRepository,
                       BookingRepository bookingRepository,
                       Clock clock,
                       @Value("${kettik.trips.decision-days:5}") int decisionDays,
                       TelegramNotifier notifier) {
        this.tripDateRepository = tripDateRepository;
        this.bookingRepository = bookingRepository;
        this.clock = clock;
        this.decisionDays = decisionDays;
        this.notifier = notifier;
    }

    /** Выезды на ближайшие days дней — для вкладки «Выезды» в кабинете менеджера. */
    public List<ManagerTripResponse> upcoming(int days) {
        LocalDate today = LocalDate.now(clock);
        return tripDateRepository.findUpcomingWithTours(today, today.plusDays(days)).stream()
                .map(this::toManagerTrip)
                .toList();
    }

    /** История действий с бронями. Через сеттер: в unit-тестах её нет – тогда ничего не записываем. */
    private BookingHistory history;

    @Autowired(required = false)
    public void setHistory(BookingHistory history) {
        this.history = history;
    }

    private static String reasonText(CancelReason reason) {
        return switch (reason) {
            case WEATHER -> "погода";
            case LOW_DEMAND -> "не набралась группа";
            case OTHER -> "другая причина";
        };
    }

    @Transactional
    public ManagerTripResponse confirm(Long tripDateId) {
        TripDate trip = findForUpdate(tripDateId);
        boolean wasConfirmed = trip.getStatus() == TripStatus.CONFIRMED;
        trip.confirm();
        if (!wasConfirmed) {
            List<Booking> bookings = bookingRepository.findByTripDateIdAndStatusIn(tripDateId, ACTIVE);
            if (history != null) bookings.forEach(b -> history.record(b, BookingEventType.TRIP_CONFIRMED, "Выезд подтверждён"));
            bookings.stream().filter(b -> b.getCustomer() != null)
                    .forEach(b -> notifier.notify(b.getCustomer(), ClientMessages.tripConfirmed(b)));
        }
        return toManagerTrip(trip);
    }

    @Transactional
    public CancelTripResponse cancel(Long tripDateId, CancelTripRequest request) {
        TripDate trip = findForUpdate(tripDateId);
        List<Booking> affected = bookingRepository.findByTripDateIdAndStatusIn(tripDateId, ACTIVE);

        String note = request.note() == null || request.note().isBlank() ? null : request.note().trim();
        trip.cancel(request.reason(), note); // бросит ошибку, если выезд уже отменён или гарантирован
        affected.forEach(Booking::markTripCancelled);
        if (history != null) {
            affected.forEach(b -> history.record(b, BookingEventType.TRIP_CANCELLED, "Выезд отменён: " + reasonText(request.reason())
                    + (note == null ? "" : " (" + note + ")")));
        }
        affected.stream().filter(b -> b.getCustomer() != null)
                .forEach(b -> notifier.notify(b.getCustomer(), ClientMessages.tripCancelled(b, request.reason(), note)));

        List<BookingResponse> toNotify = affected.stream().map(DtoMapper::toResponse).toList();
        return new CancelTripResponse(toManagerTrip(trip), toNotify);
    }

    /** Нужно ли решение по выезду: «под набор», минимум не набран, до выезда ≤ decisionDays дней. */
    boolean needsDecision(TripDate trip, LocalDate today) {
        return trip.getStatus() == TripStatus.RECRUITING
                && !trip.getDepartureDate().isAfter(today.plusDays(decisionDays));
    }

    private ManagerTripResponse toManagerTrip(TripDate trip) {
        LocalDate today = LocalDate.now(clock);
        long active = bookingRepository.countByTripDateIdAndStatusIn(trip.getId(), ACTIVE);
        LocalDate deadline = trip.getTour().isGuaranteedDeparture() ? null : trip.getDepartureDate().minusDays(decisionDays);
        return DtoMapper.toManagerTrip(trip, active, needsDecision(trip, today), deadline);
    }

    private TripDate findForUpdate(Long tripDateId) {
        return tripDateRepository.findByIdForUpdate(tripDateId)
                .orElseThrow(() -> new NotFoundException("Выезд с id " + tripDateId + " не найден"));
    }
}
