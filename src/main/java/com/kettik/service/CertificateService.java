package com.kettik.service;

import com.kettik.dto.CertificateResponse;
import com.kettik.dto.CreateCertificateRequest;
import com.kettik.entity.CertificateKind;
import com.kettik.entity.CertificateRequest;
import com.kettik.entity.CertificateStatus;
import com.kettik.entity.Tour;
import com.kettik.entity.TripDate;
import com.kettik.exception.BookingException;
import com.kettik.exception.NotFoundException;
import com.kettik.exception.TooManyAttemptsException;
import com.kettik.repository.CertificateRequestRepository;
import com.kettik.repository.TourRepository;
import com.kettik.repository.TripDateRepository;
import com.kettik.security.LoginAttemptLimiter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Подарочные сертификаты. Клиент оставляет заявку на сайте, менеджер видит её в кабинете,
 * связывается с покупателем в WhatsApp, принимает оплату и отмечает «оформлен».
 */
@Service
public class CertificateService {

    private final CertificateRequestRepository certificateRepository;
    private final TourRepository tourRepository;
    private final TripDateRepository tripDateRepository;
    private final LoginAttemptLimiter limiter;
    private final Clock clock;

    public CertificateService(CertificateRequestRepository certificateRepository, TourRepository tourRepository,
                              TripDateRepository tripDateRepository, LoginAttemptLimiter limiter, Clock clock) {
        this.certificateRepository = certificateRepository;
        this.tourRepository = tourRepository;
        this.tripDateRepository = tripDateRepository;
        this.limiter = limiter;
        this.clock = clock;
    }

    @Transactional
    public CertificateResponse create(CreateCertificateRequest request) {
        String phone = PhoneNumbers.normalize(request.buyerPhone());
        if (phone == null || phone.length() < 10) {
            throw new IllegalArgumentException("Укажите номер WhatsApp полностью");
        }
        // Защита от спама: с одного номера – не больше 5 заявок за 5 минут
        String limitKey = "certificate:" + phone;
        if (limiter.isBlocked(limitKey)) {
            throw new TooManyAttemptsException("Слишком много заявок – попробуйте через 5 минут");
        }
        limiter.recordFailure(limitKey);

        Tour tour = null;
        TripDate tripDate = null;
        Integer amount = null;
        int people = request.people() == null ? 1 : request.people();
        LocalDate today = LocalDate.now(clock);

        switch (request.kind()) {
            case AMOUNT -> {
                if (request.amount() == null) throw new IllegalArgumentException("Укажите сумму сертификата");
                amount = request.amount();
                people = 1;
            }
            case TOUR_OPEN_DATE -> tour = publishedTour(request.tourId());
            case TOUR_DATE -> {
                tour = publishedTour(request.tourId());
                if (request.tripDateId() == null) throw new IllegalArgumentException("Выберите дату выезда");
                tripDate = tripDateRepository.findById(request.tripDateId())
                        .filter(d -> d.getTour().getId().equals(request.tourId()))
                        .orElseThrow(() -> new NotFoundException("Такой даты у этого тура нет"));
                if (tripDate.isCancelled() || !tripDate.getDepartureDate().isAfter(today)) {
                    throw new BookingException("На эту дату оформить сертификат уже нельзя – выберите другую");
                }
                if (tripDate.getAvailableSeats() < people) {
                    throw new BookingException("На эту дату свободно мест: " + tripDate.getAvailableSeats());
                }
            }
        }

        CertificateRequest saved = certificateRepository.save(new CertificateRequest(
                clock.instant(), request.buyerName().trim(), phone, request.recipientName().trim(),
                request.kind(), tour, tripDate, amount, people, blankToNull(request.greeting())));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<CertificateResponse> list() {
        return certificateRepository.findAllByOrderByCreatedAtDesc().stream().map(CertificateService::toResponse).toList();
    }

    @Transactional
    public CertificateResponse setStatus(Long id, CertificateStatus status) {
        CertificateRequest certificate = certificateRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Заявка на сертификат №" + id + " не найдена"));
        certificate.setStatus(status);
        return toResponse(certificate);
    }

    private Tour publishedTour(Long tourId) {
        if (tourId == null) throw new IllegalArgumentException("Выберите тур");
        return tourRepository.findById(tourId)
                .filter(Tour::isPublished)
                .orElseThrow(() -> new NotFoundException("Тур не найден"));
    }

    static CertificateResponse toResponse(CertificateRequest c) {
        Tour tour = c.getTour();
        return new CertificateResponse(c.getId(), c.getCreatedAt(), c.getBuyerName(), c.getBuyerPhone(),
                c.getRecipientName(), c.getKind(),
                tour == null ? null : tour.getId(),
                tour == null ? null : tour.getName(),
                tour == null ? null : tour.getDurationDays(),
                c.getTripDate() == null ? null : c.getTripDate().getDepartureDate(),
                c.getAmount(), c.getPeople(), c.getTotal(), c.getGreeting(), c.getStatus());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
