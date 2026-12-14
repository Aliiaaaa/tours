package com.kettik.dto;

import com.kettik.entity.PaymentPlan;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** То, что клиент отправляет с формы «Оформление брони». */
public record CreateBookingRequest(
        @NotNull(message = "Выберите дату выезда")
        Long tripDateId,

        @NotBlank(message = "Укажите имя")
        @Size(max = 100, message = "Имя слишком длинное")
        String customerName,

        @NotBlank(message = "Укажите телефон")
        @Pattern(regexp = "^\\+?[0-9 ()-]{9,20}$", message = "Телефон в формате +996 555 123 456")
        String phone,

        @Min(value = 1, message = "Минимум 1 человек")
        @Max(value = 20, message = "Для группы больше 20 человек напишите менеджеру")
        int people,

        /** Полная оплата или предоплата (только многодневные туры). null — полная. */
        PaymentPlan paymentPlan
) {
    /** Без выбора оплаты — полная оплата. */
    public CreateBookingRequest(Long tripDateId, String customerName, String phone, int people) {
        this(tripDateId, customerName, phone, people, null);
    }
}
