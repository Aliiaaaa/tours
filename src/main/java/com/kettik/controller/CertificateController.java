package com.kettik.controller;

import com.kettik.dto.CertificateResponse;
import com.kettik.dto.CertificateStatusRequest;
import com.kettik.dto.CreateCertificateRequest;
import com.kettik.service.CertificateService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Подарочные сертификаты.
 *  POST  /api/certificates                – форма на сайте (без входа);
 *  GET   /api/manager/certificates        – заявки в кабинете менеджера;
 *  PATCH /api/manager/certificates/{id}   – менеджер меняет статус («оформлен», «отказ»).
 * /api/manager/** закрыт ролью MANAGER в SecurityConfig.
 */
@RestController
public class CertificateController {

    private final CertificateService certificateService;

    public CertificateController(CertificateService certificateService) {
        this.certificateService = certificateService;
    }

    @PostMapping("/api/certificates")
    @ResponseStatus(HttpStatus.CREATED)
    public CertificateResponse create(@Valid @RequestBody CreateCertificateRequest request) {
        return certificateService.create(request);
    }

    @GetMapping("/api/manager/certificates")
    public List<CertificateResponse> list() {
        return certificateService.list();
    }

    @PatchMapping("/api/manager/certificates/{id}")
    public CertificateResponse setStatus(@PathVariable Long id, @Valid @RequestBody CertificateStatusRequest request) {
        return certificateService.setStatus(id, request.status());
    }
}
