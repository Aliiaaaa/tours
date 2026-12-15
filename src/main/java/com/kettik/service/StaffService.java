package com.kettik.service;

import com.kettik.dto.CreateStaffRequest;
import com.kettik.dto.StaffResponse;
import com.kettik.dto.UpdateStaffRequest;
import com.kettik.entity.Staff;
import com.kettik.entity.StaffRole;
import com.kettik.exception.BookingException;
import com.kettik.exception.NotFoundException;
import com.kettik.repository.StaffRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Сотрудники Kettik: у каждого свой вход по почте и паролю.
 * Создаёт, отключает и сбрасывает пароли только админ. Сотрудник может сменить свой пароль сам.
 */
@Service
public class StaffService {

    private final StaffRepository staffRepository;
    private final PasswordEncoder passwordEncoder;

    public StaffService(StaffRepository staffRepository, PasswordEncoder passwordEncoder) {
        this.staffRepository = staffRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<StaffResponse> list() {
        return staffRepository.findAllByOrderByActiveDescNameAsc().stream().map(StaffService::toResponse).toList();
    }

    @Transactional
    public StaffResponse create(CreateStaffRequest request) {
        String email = Staff.normalizeEmail(request.email());
        if (staffRepository.existsByEmail(email)) {
            throw new BookingException("Сотрудник с почтой " + email + " уже есть");
        }
        Staff staff = new Staff(request.name().trim(), email, passwordEncoder.encode(request.password()), request.role());
        return toResponse(staffRepository.save(staff));
    }

    /** Изменить имя, роль или включить/отключить. Себя отключить или лишить прав админа нельзя – иначе не войти. */
    @Transactional
    public StaffResponse update(Long id, UpdateStaffRequest request, String currentLogin) {
        Staff staff = find(id);
        boolean itsMe = staff.getEmail().equals(Staff.normalizeEmail(currentLogin));
        if (itsMe && Boolean.FALSE.equals(request.active())) {
            throw new BookingException("Нельзя отключить самого себя");
        }
        if (itsMe && request.role() == StaffRole.MANAGER && staff.getRole() == StaffRole.ADMIN) {
            throw new BookingException("Нельзя снять с себя права админа");
        }
        if (request.name() != null && !request.name().isBlank()) staff.rename(request.name().trim());
        if (request.role() != null) staff.setRole(request.role());
        if (request.active() != null) staff.setActive(request.active());
        return toResponse(staff);
    }

    /** Сотрудник забыл пароль: админ задаёт временный, при входе сотрудник придумает свой. */
    @Transactional
    public StaffResponse resetPassword(Long id, String temporaryPassword) {
        Staff staff = find(id);
        staff.setTemporaryPassword(passwordEncoder.encode(temporaryPassword));
        return toResponse(staff);
    }

    /** Сотрудник меняет свой пароль. Нужен текущий пароль – чтобы чужой не сменил его с открытого компьютера. */
    @Transactional
    public void changeOwnPassword(String login, String currentPassword, String newPassword) {
        Staff staff = staffRepository.findByEmail(Staff.normalizeEmail(login))
                .orElseThrow(() -> new BookingException(
                        "Пароль этого входа задаётся в настройках сервера (переменная окружения), а не на сайте"));
        if (!passwordEncoder.matches(currentPassword, staff.getPasswordHash())) {
            throw new IllegalArgumentException("Текущий пароль указан неверно");
        }
        if (currentPassword.equals(newPassword)) {
            throw new IllegalArgumentException("Новый пароль должен отличаться от текущего");
        }
        staff.changePassword(passwordEncoder.encode(newPassword));
    }

    @Transactional
    public void recordLogin(String login) {
        staffRepository.findByEmail(Staff.normalizeEmail(login)).ifPresent(Staff::loggedIn);
    }

    @Transactional(readOnly = true)
    public Optional<Staff> findByLogin(String login) {
        return staffRepository.findByEmail(Staff.normalizeEmail(login));
    }

    private Staff find(Long id) {
        return staffRepository.findById(id).orElseThrow(() -> new NotFoundException("Сотрудник не найден"));
    }

    static StaffResponse toResponse(Staff s) {
        return new StaffResponse(s.getId(), s.getName(), s.getEmail(), s.getRole(), s.isActive(),
                s.isMustChangePassword(), s.getCreatedAt(), s.getLastLoginAt());
    }
}
