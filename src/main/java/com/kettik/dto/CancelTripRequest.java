package com.kettik.dto;

import com.kettik.entity.CancelReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Менеджер отменяет выезд: причина обязательна, заметка — по желанию (её увидит клиент). */
public record CancelTripRequest(
        @NotNull(message = "Укажите причину отмены")
        CancelReason reason,

        @Size(max = 500, message = "Заметка слишком длинная")
        String note
) {
}
