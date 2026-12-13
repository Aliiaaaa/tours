package com.kettik.dto;

import jakarta.validation.constraints.NotNull;

/** Перенос брони на другую дату того же тура. */
public record TransferBookingRequest(
        @NotNull(message = "Выберите новую дату")
        Long tripDateId
) {
}
