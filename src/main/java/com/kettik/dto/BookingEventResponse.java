package com.kettik.dto;

import java.time.Instant;

/** Запись истории брони для менеджера: когда, кто и что сделал. */
public record BookingEventResponse(Instant at, String actor, String text) {
}
