package com.kettik.dto;

import com.kettik.entity.CertificateKind;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Форма «Подарочный сертификат» на сайте.
 * TOUR_DATE – нужны tourId и tripDateId; TOUR_OPEN_DATE – только tourId; AMOUNT – только amount.
 */
public record CreateCertificateRequest(
        @NotBlank(message = "Укажите ваше имя")
        @Size(max = 100, message = "Имя – до 100 символов")
        String buyerName,

        @NotBlank(message = "Укажите номер WhatsApp")
        @Size(max = 30)
        String buyerPhone,

        @NotBlank(message = "Укажите, кому дарите")
        @Size(max = 100, message = "Имя получателя – до 100 символов")
        String recipientName,

        @NotNull(message = "Выберите вид сертификата")
        CertificateKind kind,

        Long tourId,

        Long tripDateId,

        @Min(value = 1000, message = "Сумма – от 1 000 сом")
        @Max(value = 1_000_000, message = "Сумма – до 1 000 000 сом")
        Integer amount,

        @Min(value = 1, message = "Хотя бы 1 человек")
        @Max(value = 20, message = "Не больше 20 человек")
        Integer people,

        @Size(max = 500, message = "Поздравление – до 500 символов")
        String greeting
) {
}
