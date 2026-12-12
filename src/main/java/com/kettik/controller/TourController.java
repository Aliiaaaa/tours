package com.kettik.controller;

import com.kettik.dto.ScheduleItemResponse;
import com.kettik.dto.TourDetailsResponse;
import com.kettik.dto.TourSummaryResponse;
import com.kettik.entity.Country;
import com.kettik.entity.TourKind;
import com.kettik.service.TourService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** Публичное API для клиентов сайта: каталог, страница тура, расписание. */
@RestController
@RequestMapping("/api")
public class TourController {

    private final TourService tourService;

    public TourController(TourService tourService) {
        this.tourService = tourService;
    }

    /** GET /api/tours?country=KG&kind=ONE_DAY — список туров с фильтрами (оба необязательны). */
    @GetMapping("/tours")
    public List<TourSummaryResponse> getTours(@RequestParam(required = false) Country country,
                                              @RequestParam(required = false) TourKind kind) {
        return tourService.search(country, kind);
    }

    /** GET /api/tours/5 — страница тура с датами и свободными местами. */
    @GetMapping("/tours/{id}")
    public TourDetailsResponse getTour(@PathVariable Long id) {
        return tourService.getDetails(id);
    }

    /** GET /api/schedule?date=2027-03-06 — что выезжает в этот день. */
    @GetMapping("/schedule")
    public List<ScheduleItemResponse> getSchedule(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return tourService.scheduleForDay(date);
    }
}
