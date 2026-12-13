package com.kettik.dto;

import com.kettik.entity.Country;
import com.kettik.entity.TourKind;

import java.util.List;

/** Полная информация о туре для его страницы. photos — адреса фотографий, первая — обложка. */
public record TourDetailsResponse(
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
        String organizerName,
        String organizerPhone,
        List<TripDateResponse> dates,
        boolean guaranteedDeparture,
        int minGroupSize,
        List<String> photos
) {
}
