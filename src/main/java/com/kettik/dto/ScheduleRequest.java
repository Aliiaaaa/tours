package com.kettik.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;

/** Расписание: создать выезды с from по to по выбранным дням недели, например по субботам и воскресеньям. */
public record ScheduleRequest(
        @NotNull(message = "Укажите дату начала")
        LocalDate from,

        @NotNull(message = "Укажите дату окончания")
        LocalDate to,

        @NotEmpty(message = "Выберите хотя бы один день недели")
        Set<DayOfWeek> daysOfWeek,

        @Min(value = 1, message = "Минимум 1 место")
        @Max(value = 100, message = "Максимум 100 мест")
        int capacity
) {
}
