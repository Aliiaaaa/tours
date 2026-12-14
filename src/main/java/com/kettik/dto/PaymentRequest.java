package com.kettik.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;

/** Менеджер записывает полученную оплату (предоплату или доплату), сом. */
public record PaymentRequest(
        @Positive(message = "Сумма должна быть больше нуля")
        @Max(value = 10_000_000, message = "Слишком большая сумма")
        int amount
) {
}
