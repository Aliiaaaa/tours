package com.kettik.telegram;

import com.kettik.entity.Booking;
import com.kettik.entity.CancelReason;
import com.kettik.entity.TripDate;

import java.time.format.DateTimeFormatter;

/** Тексты уведомлений клиенту. В одном месте — чтобы легко поправить формулировки. */
public final class ClientMessages {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private ClientMessages() {
    }

    public static String bookingCreated(Booking b) {
        return "Бронь №" + b.getId() + " создана ✅\n"
                + tripLine(b.getTripDate()) + ", " + b.getPeople() + " чел.\n"
                + "Сумма: " + som(b.getTotalPrice()) + "\n"
                + "Менеджер свяжется с вами, чтобы подтвердить бронь и договориться об оплате.";
    }

    public static String tripConfirmed(Booking b) {
        return "Выезд подтверждён — едем! 🎉\n" + tripLine(b.getTripDate()) + "\n"
                + "Бронь №" + b.getId() + ". Накануне пришлём время и место сбора.";
    }

    public static String tripCancelled(Booking b, CancelReason reason, String note) {
        String why = switch (reason) {
            case WEATHER -> "из-за погоды";
            case LOW_DEMAND -> "— не набралась группа";
            case OTHER -> "";
        };
        return "К сожалению, выезд отменён " + why + "\n" + tripLine(b.getTripDate()) + "\n"
                + (note == null ? "" : note + "\n")
                + "Бронь №" + b.getId() + ": перенесём на другую дату этого тура или вернём 100% оплаты. "
                + "Менеджер свяжется с вами, а статус можно посмотреть в профиле на сайте.";
    }

    private static String tripLine(TripDate date) {
        return "«" + date.getTour().getName() + "», " + DAY.format(date.getDepartureDate());
    }

    private static String som(int amount) {
        return String.format("%,d", amount).replace(',', ' ') + " сом";
    }
}
