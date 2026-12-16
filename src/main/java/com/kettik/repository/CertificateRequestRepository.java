package com.kettik.repository;

import com.kettik.entity.CertificateRequest;
import com.kettik.entity.CertificateStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CertificateRequestRepository extends JpaRepository<CertificateRequest, Long> {

    /** Все заявки, новые сверху. Тур и дату подгружаем сразу – для списка в кабинете. */
    @EntityGraph(attributePaths = {"tour", "tripDate"})
    List<CertificateRequest> findAllByOrderByCreatedAtDesc();

    long countByStatus(CertificateStatus status);
}
