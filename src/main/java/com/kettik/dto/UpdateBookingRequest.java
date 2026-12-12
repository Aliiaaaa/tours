package com.kettik.dto;

import com.kettik.entity.BookingStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Менеджер меняет статус брони и может оставить заметку. */
public record UpdateBookingRequest(
        @NotNull(message = "Укажите статус")
        BookingStatus status,

        @Size(max = 1000, message = "Заметка слишком длинная")
        String managerNote
) {
}
