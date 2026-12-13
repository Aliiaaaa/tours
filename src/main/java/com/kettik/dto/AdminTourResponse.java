package com.kettik.dto;

import com.kettik.entity.Country;
import com.kettik.entity.TourKind;

import java.util.List;

/** Тур в админке: все поля, включая черновик/опубликован, фото и даты (с прошлой недели и дальше). */
public record AdminTourResponse(
        Long id,
        String name,
        Country country,
        TourKind kind,
        int durationDays,
        Integer price,
        Integer oldPrice,
        String place,
        String description,
        List<String> included,
        boolean guaranteedDeparture,
        int minGroupSize,
        boolean published,
        List<PhotoResponse> photos,
        List<AdminTripDateResponse> dates,
        boolean hasBookings
) {
}
