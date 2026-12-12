package com.kettik.exception;

/**
 * Бронь невозможна по бизнес-правилам → HTTP 409.
 * Например: мест не хватает, дата уже прошла, цена «по запросу».
 */
public class BookingException extends RuntimeException {

    public BookingException(String message) {
        super(message);
    }
}
