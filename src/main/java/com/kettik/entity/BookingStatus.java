package com.kettik.entity;

/**
 * Статус брони — это и есть воронка продаж менеджера.
 * NEW → CONFIRMED → PAID, или в любой момент CANCELLED.
 */
public enum BookingStatus {
    NEW,        // клиент оставил заявку на сайте
    CONFIRMED,  // менеджер связался и подтвердил
    PAID,       // клиент оплатил
    CANCELLED   // отказ — места возвращаются в продажу
}
