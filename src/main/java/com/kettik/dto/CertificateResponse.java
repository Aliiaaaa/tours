package com.kettik.dto;

import com.kettik.entity.CertificateKind;
import com.kettik.entity.CertificateStatus;

import java.time.Instant;
import java.time.LocalDate;

/** Заявка на сертификат в кабинете менеджера. total – цена (null, если цена тура «по запросу»). */
public record CertificateResponse(
        Long id,
        Instant createdAt,
        String buyerName,
        String buyerPhone,
        String recipientName,
        CertificateKind kind,
        Long tourId,
        String tourName,
        Integer tourDays,
        LocalDate departureDate,
        Integer amount,
        int people,
        Integer total,
        String greeting,
        CertificateStatus status
) {
}
