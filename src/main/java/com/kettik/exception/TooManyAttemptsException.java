package com.kettik.exception;

/** Слишком много неудачных попыток входа → HTTP 429. */
public class TooManyAttemptsException extends RuntimeException {

    public TooManyAttemptsException(String message) {
        super(message);
    }
}
