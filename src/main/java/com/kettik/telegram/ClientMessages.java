package com.kettik.telegram;

import com.kettik.entity.Booking;
import com.kettik.entity.CancelReason;
import com.kettik.entity.PaymentPlan;
import com.kettik.entity.Tour;
import com.kettik.entity.TripDate;

import java.time.format.DateTimeFormatter;

/** Тексты уведомлений клиенту. В одном месте – чтобы легко поправить формулировки. */
public final class ClientMessages {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM HH:mm")
            .withZone(java.time.ZoneId.of("Asia/Bishkek"));

    private ClientMessages() {
    }

    public static String bookingCreated(Booking b, int minimumPayment) {
        String pay = b.getPaymentPlan() == PaymentPlan.PREPAYMENT
                ? "Предоплата: от " + som(minimumPayment) + ", остальное – до выезда."
                : "Оплата: " + som(b.getTotalPrice()) + ".";
        String deadline = b.getPaymentDeadline() == null ? ""
                : "\n⏳ Внесите оплату до " + DATE_TIME.format(b.getPaymentDeadline()) + " – иначе бронь отменится и места уйдут в продажу.";
        return "Бронь №" + b.getId() + " создана ✅\n"
                + tripLine(b.getTripDate()) + ", " + b.getPeople() + " чел.\n"
                + meetingLines(b.getTripDate().getTour())
                + "Сумма: " + som(b.getTotalPrice()) + ". " + pay
                + deadline + "\n"
                + "Менеджер пришлёт реквизиты для оплаты.";
    }

    public static String paymentReceived(Booking b, int amount) {
        int left = b.getTotalPrice() - b.getPaidAmount();
        return "Оплата получена: " + som(amount) + " ✅\n" + tripLine(b.getTripDate()) + ", бронь №" + b.getId() + "\n"
                + (left > 0 ? "Осталось доплатить до выезда: " + som(left) + "." : "Бронь оплачена полностью. До встречи!");
    }

    public static String bookingExpired(Booking b) {
        return "Бронь №" + b.getId() + " отменена: оплата не поступила вовремя.\n" + tripLine(b.getTripDate()) + "\n"
                + "Если ещё хотите поехать – оформите бронь заново на сайте, пока есть места.";
    }

    public static String cancelledByClient(Booking b) {
        return "Бронь №" + b.getId() + " отменена.\n" + tripLine(b.getTripDate()) + "\nБудем рады видеть вас в другой поездке!";
    }

    public static String refundRequested(Booking b, int amount) {
        return "Вы отказались от брони №" + b.getId() + ".\n" + tripLine(b.getTripDate()) + "\n"
                + "Вернём " + som(amount) + " – менеджер свяжется с вами, чтобы оформить возврат.";
    }

    public static String refunded(Booking b, int amount) {
        return "Возврат по брони №" + b.getId() + " оформлен: " + som(amount) + ".\n" + tripLine(b.getTripDate());
    }

    public static String transferredByClient(Booking b) {
        return "Бронь №" + b.getId() + " перенесена ✅\nНовая дата: " + tripLine(b.getTripDate()) + ", " + b.getPeople() + " чел.";
    }

    public static String tripConfirmed(Booking b) {
        return "Выезд подтверждён – едем! 🎉\n" + tripLine(b.getTripDate()) + "\n"
                + "Бронь №" + b.getId() + ". Накануне пришлём время и место сбора.";
    }

    public static String tripCancelled(Booking b, CancelReason reason, String note) {
        String why = switch (reason) {
            case WEATHER -> "из-за погоды";
            case LOW_DEMAND -> "– не набралась группа";
            case OTHER -> "";
        };
        return "К сожалению, выезд отменён " + why + "\n" + tripLine(b.getTripDate()) + "\n"
                + (note == null ? "" : note + "\n")
                + "Бронь №" + b.getId() + ": перенесём на другую дату этого тура или вернём 100% оплаты. "
                + "Менеджер свяжется с вами, а статус можно посмотреть в профиле на сайте.";
    }

    public static String tripReminder(Booking b) {
        Tour tour = b.getTripDate().getTour();
        String meeting = meetingLines(tour);
        return "Напоминаем: завтра выезд 🏔\n" + tripLine(b.getTripDate()) + "\n"
                + (meeting.isEmpty() ? "Время и место сбора пришлёт менеджер.\n" : meeting)
                + "Бронь №" + b.getId() + ", " + b.getPeople() + " чел.\n"
                + "Возьмите паспорт и удобную одежду по погоде. Хорошей поездки!";
    }

    /**
     * Время и место сбора + ссылка на карту – каждая на своей строке, с переводом строки в конце.
     * Пусто, если в туре ничего из этого не заполнено.
     */
    static String meetingLines(Tour tour) {
        StringBuilder text = new StringBuilder();
        if (tour.getMeetingTime() != null && tour.getMeetingPoint() != null) {
            text.append("📍 Сбор: ").append(TIME.format(tour.getMeetingTime())).append(", ").append(tour.getMeetingPoint()).append('\n');
        } else if (tour.getMeetingTime() != null) {
            text.append("📍 Сбор в ").append(TIME.format(tour.getMeetingTime())).append(". Место сбора пришлёт менеджер.\n");
        } else if (tour.getMeetingPoint() != null) {
            text.append("📍 Место сбора: ").append(tour.getMeetingPoint()).append(". Время пришлёт менеджер.\n");
        }
        if (tour.getMapUrl() != null) {
            text.append("🗺 На карте: ").append(tour.getMapUrl()).append('\n');
        }
        return text.toString();
    }

    private static String tripLine(TripDate date) {
        return "«" + date.getTour().getName() + "», " + DAY.format(date.getDepartureDate());
    }

    private static String som(int amount) {
        return String.format("%,d", amount).replace(',', ' ') + " сом";
    }
}
