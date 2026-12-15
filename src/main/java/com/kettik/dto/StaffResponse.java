package com.kettik.dto;

import com.kettik.entity.StaffRole;

import java.time.Instant;

/** Сотрудник в админке. Пароль (даже хэш) наружу не отдаём. */
public record StaffResponse(
        Long id,
        String name,
        String email,
        StaffRole role,
        boolean active,
        boolean mustChangePassword,
        Instant createdAt,
        Instant lastLoginAt
) {
}
