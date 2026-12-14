package com.kettik.dto;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/** Админ отмечает в календаре несколько дат сразу (например, 30 декабря и 1 января). */
public record AddDatesRequest(
        @NotEmpty(message = "Выберите хотя бы одну дату")
        @Size(max = 60, message = "За раз можно добавить не больше 60 дат")
        List<@NotNull @FutureOrPresent(message = "Дата не может быть в прошлом") LocalDate> dates,

        @Min(value = 1, message = "Минимум 1 место")
        @Max(value = 100, message = "Максимум 100 мест")
        int capacity
) {
}
