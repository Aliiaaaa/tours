package com.kettik.dto;

/** Настройки для кабинета менеджера. paymentDetails – реквизиты для оплаты (пусто, если не заданы). */
public record ManagerSettingsResponse(String paymentDetails) {
}
