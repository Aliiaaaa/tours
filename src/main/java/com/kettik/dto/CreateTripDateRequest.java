package com.kettik.dto;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** Менеджер добавляет дату выезда к туру. */
public record CreateTripDateRequest(
        @NotNull(message = "Укажите дату")
        @FutureOrPresent(message = "Дата не может быть в прошлом")
        LocalDate departureDate,

        @Min(value = 1, message = "Минимум 1 место")
        @Max(value = 100, message = "Максимум 100 мест")
        int capacity
) {
}
