package com.kettik.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Новое количество мест на выезде. */
public record CapacityRequest(
        @Min(value = 1, message = "Минимум 1 место")
        @Max(value = 100, message = "Максимум 100 мест")
        int capacity
) {
}
