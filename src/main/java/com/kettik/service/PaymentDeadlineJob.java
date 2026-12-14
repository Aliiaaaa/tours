package com.kettik.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Каждые 10 минут отменяет брони, которые не оплатили за 2 дня (см. BookingService.expireUnpaid). */
@Component
public class PaymentDeadlineJob {

    private static final Logger log = LoggerFactory.getLogger(PaymentDeadlineJob.class);

    private final BookingService bookingService;

    public PaymentDeadlineJob(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @Scheduled(fixedDelayString = "${kettik.payment.check-interval:PT10M}", initialDelayString = "PT1M")
    public void run() {
        int expired = bookingService.expireUnpaid();
        if (expired > 0) {
            log.info("Отменено неоплаченных броней: {}", expired);
        }
    }
}
