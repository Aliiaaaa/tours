package com.kettik.controller;

import com.kettik.dto.AccountResponse;
import com.kettik.dto.BookingResponse;
import com.kettik.dto.UpdateAccountRequest;
import com.kettik.security.SessionSignIn;
import com.kettik.service.CustomerService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Профиль клиента. Все адреса — только после входа (роль CUSTOMER, см. SecurityConfig). */
@RestController
@RequestMapping("/api/account")
public class AccountController {

    private final CustomerService customerService;

    public AccountController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @GetMapping("/me")
    public AccountResponse me(Authentication authentication) {
        return customerService.account(id(authentication));
    }

    @PatchMapping("/me")
    public AccountResponse update(@Valid @RequestBody UpdateAccountRequest request, Authentication authentication) {
        return customerService.update(id(authentication), request);
    }

    /** Мои брони — все брони аккаунта, включая сделанные раньше без входа на подтверждённый номер. */
    @GetMapping("/bookings")
    public List<BookingResponse> bookings(Authentication authentication) {
        return customerService.bookings(id(authentication));
    }

    /** При входе: избранное из браузера добавляем к избранному в аккаунте. */
    @PostMapping("/favorites/merge")
    public List<Long> mergeFavorites(@RequestBody List<Long> tourIds, Authentication authentication) {
        return customerService.mergeFavorites(id(authentication), tourIds);
    }

    @PutMapping("/favorites")
    public List<Long> replaceFavorites(@RequestBody List<Long> tourIds, Authentication authentication) {
        return customerService.replaceFavorites(id(authentication), tourIds);
    }

    private static Long id(Authentication authentication) {
        Long id = SessionSignIn.customerId(authentication);
        if (id == null) throw new IllegalStateException("Нужен вход клиента");
        return id;
    }
}
