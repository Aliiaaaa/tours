package com.kettik.service;

import com.kettik.dto.BookingResponse;
import com.kettik.dto.CreateBookingRequest;
import com.kettik.dto.UpdateBookingRequest;
import com.kettik.entity.Booking;
import com.kettik.entity.BookingEventType;
import com.kettik.entity.BookingStatus;
import com.kettik.entity.Customer;
import com.kettik.entity.PaymentPlan;
import com.kettik.entity.Tour;
import com.kettik.entity.TripDate;
import com.kettik.exception.BookingException;
import com.kettik.exception.NotFoundException;
import com.kettik.repository.BookingRepository;
import com.kettik.repository.TripDateRepository;
import com.kettik.telegram.ClientMessages;
import com.kettik.telegram.TelegramNotifier;
import org.springframework.beans.factory.annotation.Autowired;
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
 *     или оформить возврат 100%;
 *  8. оплата: полная или предоплата (только многодневные); без оплаты бронь держится 2 дня (см. BookingPolicy);
 *  9. клиент сам: отменяет неоплаченную бронь, отказывается с возвратом за 7+ дней, переносит за 3+ дня.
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
    private final BookingPolicy policy;

    public BookingService(BookingRepository bookingRepository,
                          TripDateRepository tripDateRepository,
                          Clock clock,
                          CustomerService customerService,
                          TelegramNotifier notifier,
                          BookingPolicy policy) {
        this.bookingRepository = bookingRepository;
        this.tripDateRepository = tripDateRepository;
        this.clock = clock;
        this.customerService = customerService;
        this.notifier = notifier;
        this.policy = policy;
    }


    /**
     * История действий с бронями (кто подтвердил, кто записал оплату).
     * Подключается отдельно, через сеттер: в unit-тестах её нет – тогда просто ничего не записываем.
     */
    private BookingHistory history;

    @Autowired(required = false)
    public void setHistory(BookingHistory history) {
        this.history = history;
    }

    private void log(Booking booking, BookingEventType type, String text) {
        log(booking, type, null, text);
    }

    private void log(Booking booking, BookingEventType type, Integer amount, String text) {
        if (history != null) history.record(booking, type, amount, text);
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
        PaymentPlan plan = request.paymentPlan() == null ? PaymentPlan.FULL : request.paymentPlan();
        if (plan == PaymentPlan.PREPAYMENT && !policy.prepaymentAllowed(tour)) {
            throw new IllegalArgumentException("Предоплата доступна только для многодневных туров");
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
        // Без оплаты бронь держится 2 дня (но не дольше начала дня выезда), потом сгорит — см. expireUnpaid()
        booking.setPaymentTerms(plan, policy.paymentDeadline(clock.instant(), tripDate.getDepartureDate()));
        Booking saved = bookingRepository.save(booking);
        log(saved, BookingEventType.CREATED, "Бронь создана: " + saved.getPeople() + " чел., "
                + (plan == PaymentPlan.PREPAYMENT ? "предоплата" : "полная оплата"));
        if (customerId != null) {
            Customer customer = customerService.find(customerId);
            saved.attachTo(customer);
            customerService.rememberPhoneFromBooking(customer, request.phone());
            notifier.notify(customer, ClientMessages.bookingCreated(saved, policy.minimumPayment(saved)));
        }
        return toResponse(saved);
    }

    public BookingResponse get(Long bookingId) {
        return toResponse(findBooking(bookingId));
    }

    /** Список броней для менеджера. status = null — все брони. */
    public List<BookingResponse> list(BookingStatus status) {
        List<Booking> bookings = status == null
                ? bookingRepository.findAllByOrderByCreatedAtDesc()
                : bookingRepository.findByStatusOrderByCreatedAtDesc(status);
        return bookings.stream().map(this::toResponse).toList();
    }

    @Transactional
    public BookingResponse update(Long bookingId, UpdateBookingRequest request) {
        Booking booking = findBooking(bookingId);
        BookingStatus newStatus = request.status();

        // Статус тот же – меняется только заметка. Так заметку можно оставить у любой брони,
        // даже с предоплатой, возвратом или отменённым выездом
        if (newStatus == booking.getStatus()) {
            saveNote(booking, request.managerNote());
            return toResponse(booking);
        }
        if (booking.getStatus() == BookingStatus.TRIP_CANCELLED || booking.getStatus() == BookingStatus.REFUNDED
                || booking.getStatus() == BookingStatus.REFUND_REQUESTED) {
            throw new BookingException("По этой брони нужен перенос или возврат — статус вручную не меняется");
        }
        if (newStatus == BookingStatus.TRIP_CANCELLED || newStatus == BookingStatus.REFUNDED
                || newStatus == BookingStatus.REFUND_REQUESTED || newStatus == BookingStatus.EXPIRED
                || newStatus == BookingStatus.PREPAID) {
            throw new IllegalArgumentException("Этот статус ставится автоматически (оплата, отмена выезда, возврат)");
        }
        if (booking.isCancelled() && newStatus != BookingStatus.CANCELLED) {
            throw new BookingException("Отменённую бронь нельзя восстановить — создайте новую");
        }
        if (newStatus == BookingStatus.CANCELLED && !booking.isCancelled()) {
            TripDate tripDate = tripDateRepository.findByIdForUpdate(booking.getTripDate().getId())
                    .orElseThrow(() -> new NotFoundException("Дата выезда не найдена"));
            tripDate.releaseSeats(booking.getPeople());
        }

        BookingStatus oldStatus = booking.getStatus();
        int paidBefore = booking.getPaidAmount();
        if (newStatus == BookingStatus.PAID && booking.getStatus() != BookingStatus.PAID) {
            booking.markFullyPaid(); // «Оплачено» вручную = вся сумма получена
        } else {
            booking.setStatus(newStatus);
        }
        if (oldStatus != booking.getStatus()) {
            String change = "Статус: " + BookingHistory.statusName(oldStatus) + " → " + BookingHistory.statusName(booking.getStatus());
            int received = booking.getPaidAmount() - paidBefore; // «Оплачена» вручную – значит, получили остаток
            if (received > 0) {
                log(booking, BookingEventType.PAYMENT, received, change + " (получено " + received + " сом)");
            } else {
                log(booking, booking.getStatus() == BookingStatus.CANCELLED ? BookingEventType.CANCELLED : BookingEventType.STATUS, change);
            }
        }
        saveNote(booking, request.managerNote());
        return toResponse(booking);
    }

    private void saveNote(Booking booking, String note) {
        if (note != null && !Objects.equals(note.trim(), booking.getManagerNote())) {
            booking.setManagerNote(note.trim());
            log(booking, BookingEventType.NOTE, "Изменён комментарий");
        }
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
        log(booking, BookingEventType.TRANSFER, "Перенесено с " + oldDate.getDepartureDate().format(DAY) + " на " + newDate.getDepartureDate().format(DAY));
        return toResponse(booking);
    }

    /** Возврат денег: после отмены выезда турфирмой или когда клиент вовремя отказался от оплаченной брони. */
    @Transactional
    public BookingResponse refund(Long bookingId) {
        Booking booking = findBooking(bookingId);
        if (booking.getStatus() != BookingStatus.TRIP_CANCELLED && booking.getStatus() != BookingStatus.REFUND_REQUESTED) {
            throw new BookingException("Возврат оформляется по брони с отменённого выезда или по запросу клиента");
        }
        int amount = booking.refundAmount();
        boolean tripCancelled = booking.getStatus() == BookingStatus.TRIP_CANCELLED;
        booking.markRefunded();
        String note = amount == 0 ? "Бронь закрыта, оплаты не было"
                : (tripCancelled ? "Возврат 100%: " : "Возврат: ") + amount + " сом";
        booking.setManagerNote(appendNote(booking.getManagerNote(), note));
        log(booking, BookingEventType.REFUND, amount, note);
        if (amount > 0) notifier.notify(booking.getCustomer(), ClientMessages.refunded(booking, amount));
        return toResponse(booking);
    }

    // ---------- Оплата ----------

    /** Менеджер получил деньги: предоплату или доплату. Сумма копится; набралась вся — «Оплачено». */
    @Transactional
    public BookingResponse recordPayment(Long bookingId, int amount) {
        Booking booking = findBooking(bookingId);
        if (!booking.isActive()) {
            throw new BookingException("Оплату можно записать только по действующей брони");
        }
        if (amount <= 0) {
            throw new IllegalArgumentException("Сумма должна быть больше нуля");
        }
        int left = booking.getTotalPrice() - booking.getPaidAmount();
        if (amount > left) {
            throw new IllegalArgumentException("Это больше, чем осталось оплатить: " + left + " сом");
        }
        booking.recordPayment(amount, policy.minimumPayment(booking));
        booking.setManagerNote(appendNote(booking.getManagerNote(),
                "Получено " + amount + " сом (" + LocalDate.now(clock).format(DAY) + ")"));
        log(booking, BookingEventType.PAYMENT, amount, "Записана оплата " + amount + " сом (всего " + booking.getPaidAmount() + " из " + booking.getTotalPrice() + ")");
        notifier.notify(booking.getCustomer(), ClientMessages.paymentReceived(booking, amount));
        return toResponse(booking);
    }

    /**
     * Брони без оплаты, у которых прошёл срок (2 дня), отменяются сами: места возвращаются в продажу,
     * клиенту приходит сообщение. Вызывается по расписанию (PaymentDeadlineJob). Возвращает, сколько отменили.
     */
    @Transactional
    public int expireUnpaid() {
        int expired = 0;
        List<Booking> overdue = bookingRepository.findByStatusInAndPaymentDeadlineBefore(
                List.of(BookingStatus.NEW, BookingStatus.CONFIRMED), clock.instant());
        for (Booking booking : overdue) {
            if (booking.getPaidAmount() >= policy.minimumPayment(booking)) continue;
            lockDate(booking.getTripDate().getId()).releaseSeats(booking.getPeople());
            booking.markExpired();
            booking.setManagerNote(appendNote(booking.getManagerNote(), "Отменена автоматически: не оплачена вовремя"));
            log(booking, BookingEventType.EXPIRED, "Отменена автоматически: не оплачена вовремя");
            notifier.notify(booking.getCustomer(), ClientMessages.bookingExpired(booking));
            expired++;
        }
        return expired;
    }

    // ---------- Действия клиента со своей бронью ----------

    /** Брони клиента с правилами: что он может сделать сам. */
    public List<BookingResponse> clientBookings(Long customerId) {
        return bookingRepository.findByCustomerIdOrderByCreatedAtDesc(customerId).stream().map(this::toResponse).toList();
    }

    /**
     * Клиент отменяет бронь. Не оплачена — отменяем сразу. Оплачена и до выезда 7+ дней — отказ с возвратом:
     * места освобождаются, менеджер возвращает деньги. Позже — нельзя (только перенос до 3 дней).
     */
    @Transactional
    public BookingResponse clientCancel(Long customerId, Long bookingId) {
        Booking booking = findClientBooking(customerId, bookingId);
        BookingPolicy.ClientActions actions = policy.actions(booking);
        if (actions.canCancel()) {
            lockDate(booking.getTripDate().getId()).releaseSeats(booking.getPeople());
            booking.setStatus(BookingStatus.CANCELLED);
            booking.setManagerNote(appendNote(booking.getManagerNote(), "Клиент отменил бронь на сайте"));
            log(booking, BookingEventType.CANCELLED, "Отменил(а) бронь на сайте");
            notifier.notify(booking.getCustomer(), ClientMessages.cancelledByClient(booking));
        } else if (actions.canRequestRefund()) {
            lockDate(booking.getTripDate().getId()).releaseSeats(booking.getPeople());
            booking.requestRefund();
            booking.setManagerNote(appendNote(booking.getManagerNote(),
                    "Клиент отказался на сайте — вернуть " + booking.refundAmount() + " сом"));
            log(booking, BookingEventType.REFUND_REQUEST, "Отказался на сайте – нужно вернуть " + booking.refundAmount() + " сом");
            notifier.notify(booking.getCustomer(), ClientMessages.refundRequested(booking, booking.refundAmount()));
        } else if (booking.isActive() && actions.canTransfer()) {
            throw new BookingException("Вернуть деньги можно не позже чем за " + policy.refundDays()
                    + " дней до выезда. Сейчас бронь можно только перенести на другую дату");
        } else {
            throw new BookingException("До выезда меньше " + policy.transferDays()
                    + " дней — отменить или перенести бронь уже нельзя");
        }
        return toResponse(booking);
    }

    /** Клиент переносит бронь на другую дату того же тура (не позже чем за 3 дня до выезда). Оплата сохраняется. */
    @Transactional
    public BookingResponse clientTransfer(Long customerId, Long bookingId, Long newTripDateId) {
        Booking booking = findClientBooking(customerId, bookingId);
        if (!policy.actions(booking).canTransfer()) {
            throw new BookingException("Перенести можно не позже чем за " + policy.transferDays() + " дня до выезда");
        }
        TripDate oldDate = booking.getTripDate();
        if (Objects.equals(oldDate.getId(), newTripDateId)) {
            throw new IllegalArgumentException("Выберите другую дату");
        }
        // Блокируем обе даты в одном порядке (по id), чтобы два одновременных переноса не заблокировали друг друга
        TripDate first = lockDate(Math.min(oldDate.getId(), newTripDateId));
        TripDate second = lockDate(Math.max(oldDate.getId(), newTripDateId));
        TripDate newDate = first.getId().equals(newTripDateId) ? first : second;
        TripDate lockedOld = first.getId().equals(newTripDateId) ? second : first;

        if (!Objects.equals(newDate.getTour().getId(), oldDate.getTour().getId())) {
            throw new BookingException("Перенести можно только на другую дату этого же тура");
        }
        if (newDate.isCancelled()) {
            throw new BookingException("Этот выезд отменён — выберите другую дату");
        }
        if (!newDate.getDepartureDate().isAfter(LocalDate.now(clock))) {
            throw new BookingException("Выберите дату не раньше завтрашней");
        }
        if (booking.getPeople() > newDate.getAvailableSeats()) {
            throw new BookingException("На эту дату не хватает мест — выберите другую");
        }
        lockedOld.releaseSeats(booking.getPeople());
        newDate.reserveSeats(booking.getPeople());
        booking.moveTo(newDate);
        booking.setManagerNote(appendNote(booking.getManagerNote(),
                "Клиент перенёс с " + oldDate.getDepartureDate().format(DAY) + " на " + newDate.getDepartureDate().format(DAY)));
        notifier.notify(booking.getCustomer(), ClientMessages.transferredByClient(booking));
        log(booking, BookingEventType.TRANSFER, "Перенёс(ла) на сайте с " + oldDate.getDepartureDate().format(DAY) + " на " + newDate.getDepartureDate().format(DAY));
        return toResponse(booking);
    }

    private Booking findClientBooking(Long customerId, Long bookingId) {
        Booking booking = findBooking(bookingId);
        // Чужая бронь — отвечаем «не найдена», чтобы не подсказывать, что такая бронь существует
        if (booking.getCustomer() == null || !booking.getCustomer().getId().equals(customerId)) {
            throw new NotFoundException("Бронь с id " + bookingId + " не найдена");
        }
        return booking;
    }

    private TripDate lockDate(Long tripDateId) {
        return tripDateRepository.findByIdForUpdate(tripDateId)
                .orElseThrow(() -> new NotFoundException("Дата выезда не найдена"));
    }

    private BookingResponse toResponse(Booking booking) {
        return DtoMapper.toResponse(booking, policy);
    }

    private static String appendNote(String current, String addition) {
        return current == null || current.isBlank() ? addition : current + ". " + addition;
    }

    private Booking findBooking(Long bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new NotFoundException("Бронь с id " + bookingId + " не найдена"));
    }
}
