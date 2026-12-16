package com.kettik.entity;

/** Какой сертификат хотят подарить. */
public enum CertificateKind {
    /** Конкретный тур на конкретную дату выезда */
    TOUR_DATE,
    /** Конкретный тур, дату получатель выберет сам */
    TOUR_OPEN_DATE,
    /** Сумма в сомах – на любой тур */
    AMOUNT
}
