package com.kettik.service;

import com.kettik.entity.Booking;
import com.kettik.entity.TripDate;
import com.kettik.entity.TripStatus;
import com.kettik.repository.BookingRepository;
import com.kettik.repository.TripDateRepository;
import com.kettik.telegram.ClientMessages;
import com.kettik.telegram.TelegramNotifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;

/**
 * Напоминание в Telegram накануне выезда: «Завтра выезд, сбор в 7:00 у ...».
 *
 * Как работает:
 *  - каждый день в 19:00 по Бишкеку (настройка kettik.reminders.cron) Spring сам вызывает sendTomorrowReminders();
 *  - берём только подтверждённые выезды на завтра — «под набор» без решения не напоминаем;
 *  - пишем клиентам с активными бронями (новая, подтверждена, оплачена), у кого привязан Telegram;
 *  - отмечаем в брони, что напомнили, — если сервер перезапустят и задача сработает ещё раз, дубля не будет.
 */
@Service
public class TripReminderService {

    private static final Logger log = LoggerFactory.getLogger(TripReminderService.class);

    private final TripDateRepository tripDateRepository;
    private final BookingRepository bookingRepository;
    private final TelegramNotifier notifier;
    private final Clock clock;

    public TripReminderService(TripDateRepository tripDateRepository, BookingRepository bookingRepository,
                               TelegramNotifier notifier, Clock clock) {
        this.tripDateRepository = tripDateRepository;
        this.bookingRepository = bookingRepository;
        this.notifier = notifier;
        this.clock = clock;
    }

    /** Возвращает, скольким клиентам отправили напоминание. */
    @Scheduled(cron = "${kettik.reminders.cron:0 0 19 * * *}", zone = "Asia/Bishkek")
    @Transactional
    public int sendTomorrowReminders() {
        LocalDate tomorrow = LocalDate.now(clock).plusDays(1);
        int sent = 0;
        for (TripDate trip : tripDateRepository.findByDepartureDateAndStatus(tomorrow, TripStatus.CONFIRMED)) {
            for (Booking booking : bookingRepository.findByTripDateIdAndStatusIn(trip.getId(), TripService.ACTIVE)) {
                if (booking.getReminderSentAt() != null || booking.getCustomer() == null
                        || booking.getCustomer().getTelegramChatId() == null) {
                    continue;
                }
                notifier.notify(booking.getCustomer(), ClientMessages.tripReminder(booking));
                booking.markReminderSent(clock.instant());
                sent++;
            }
        }
        log.info("Напоминания о выездах на {}: отправлено {}", tomorrow, sent);
        return sent;
    }
}
