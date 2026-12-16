package com.kettik.dto;

import com.kettik.entity.CertificateStatus;
import jakarta.validation.constraints.NotNull;

/** Менеджер меняет статус заявки на сертификат. */
public record CertificateStatusRequest(
        @NotNull(message = "Укажите статус")
        CertificateStatus status
) {
}
