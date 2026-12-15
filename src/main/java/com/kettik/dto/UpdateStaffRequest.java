package com.kettik.dto;

import com.kettik.entity.StaffRole;
import jakarta.validation.constraints.Size;

/** Изменить сотрудника: любое поле можно не передавать – тогда оно не меняется. */
public record UpdateStaffRequest(
        @Size(min = 1, max = 100, message = "Имя – до 100 символов")
        String name,
        StaffRole role,
        Boolean active
) {
}
