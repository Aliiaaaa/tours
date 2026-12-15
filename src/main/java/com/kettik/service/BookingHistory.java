package com.kettik.service;

import com.kettik.dto.BookingEventResponse;
import com.kettik.entity.Booking;
import com.kettik.entity.BookingEvent;
import com.kettik.entity.BookingEventType;
import com.kettik.entity.BookingStatus;
import com.kettik.entity.Staff;
import com.kettik.repository.BookingEventRepository;
import com.kettik.repository.StaffRepository;
import com.kettik.security.CustomerAuthentication;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Map;

/**
 * История брони: кто и когда её подтвердил, записал оплату, перенёс, отменил.
 * «Кто» определяем сами по тому, кто сейчас вошёл: сотрудник (его имя), клиент или «Система»
 * (действие по расписанию – например, бронь сгорела без оплаты).
 */
@Service
public class BookingHistory {

    static final String CLIENT = "Клиент";
    static final String SYSTEM = "Система";

    private static final Map<BookingStatus, String> STATUS = Map.of(
            BookingStatus.NEW, "Новая",
            BookingStatus.CONFIRMED, "Подтверждена",
            BookingStatus.PREPAID, "Предоплата",
            BookingStatus.PAID, "Оплачена",
            BookingStatus.CANCELLED, "Отказ",
            BookingStatus.EXPIRED, "Не оплатили",
            BookingStatus.REFUND_REQUESTED, "Нужен возврат",
            BookingStatus.TRIP_CANCELLED, "Выезд отменён",
            BookingStatus.REFUNDED, "Возврат оформлен");

    private final BookingEventRepository eventRepository;
    private final StaffRepository staffRepository;
    private final Clock clock;

    public BookingHistory(BookingEventRepository eventRepository, StaffRepository staffRepository, Clock clock) {
        this.eventRepository = eventRepository;
        this.staffRepository = staffRepository;
        this.clock = clock;
    }

    /** Записать действие от имени того, кто сейчас вошёл. */
    @Transactional
    public void record(Booking booking, BookingEventType type, String text) {
        record(booking, type, null, text);
    }

    /** То же, с суммой – для оплат и возвратов (по ним считается отчёт). */
    @Transactional
    public void record(Booking booking, BookingEventType type, Integer amount, String text) {
        eventRepository.save(new BookingEvent(booking, clock.instant(), currentActor(), type, amount, text));
    }

    @Transactional(readOnly = true)
    public List<BookingEventResponse> of(Long bookingId) {
        return eventRepository.findByBookingIdOrderByCreatedAtAscIdAsc(bookingId).stream()
                .map(e -> new BookingEventResponse(e.getCreatedAt(), e.getActor(), e.getText()))
                .toList();
    }

    static String statusName(BookingStatus status) {
        return STATUS.getOrDefault(status, status.name());
    }

    /** Кто сейчас действует: имя сотрудника, «Клиент» или «Система». */
    String currentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return SYSTEM;
        }
        if (auth instanceof CustomerAuthentication) {
            return CLIENT;
        }
        return staffRepository.findByEmail(Staff.normalizeEmail(auth.getName()))
                .map(Staff::getName)
                .orElse(auth.getName()); // встроенный вход: admin / manager
    }
}
