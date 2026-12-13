package com.kettik.dto;

import java.util.List;

/** Результат отмены выезда: сам выезд и брони, клиентов которых нужно оповестить. */
public record CancelTripResponse(
        ManagerTripResponse trip,
        List<BookingResponse> affectedBookings
) {
}
