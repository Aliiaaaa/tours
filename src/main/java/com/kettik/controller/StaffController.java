package com.kettik.controller;

import com.kettik.dto.CreateStaffRequest;
import com.kettik.dto.PasswordRequest;
import com.kettik.dto.StaffResponse;
import com.kettik.dto.UpdateStaffRequest;
import com.kettik.service.StaffService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Сотрудники – только для админа (/api/admin/** закрыт ролью ADMIN в SecurityConfig). */
@RestController
@RequestMapping("/api/admin/staff")
public class StaffController {

    private final StaffService staffService;

    public StaffController(StaffService staffService) {
        this.staffService = staffService;
    }

    @GetMapping
    public List<StaffResponse> list() {
        return staffService.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StaffResponse create(@Valid @RequestBody CreateStaffRequest request) {
        return staffService.create(request);
    }

    @PatchMapping("/{id}")
    public StaffResponse update(@PathVariable Long id, @Valid @RequestBody UpdateStaffRequest request, Authentication auth) {
        return staffService.update(id, request, auth.getName());
    }

    /** Задать временный пароль (сотрудник забыл свой). */
    @PostMapping("/{id}/password")
    public StaffResponse resetPassword(@PathVariable Long id, @Valid @RequestBody PasswordRequest request) {
        return staffService.resetPassword(id, request.password());
    }
}
