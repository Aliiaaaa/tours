package com.kettik.dto;

import com.kettik.entity.Country;
import com.kettik.entity.TourKind;

import java.time.LocalTime;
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
        List<String> photos,
        LocalTime meetingTime,
        String meetingPoint,
        /** Ссылка на место сбора в 2ГИС или null */
        String mapUrl,
        /** Что не входит в стоимость */
        List<String> notIncluded,
        /** Адрес PDF с программой или null */
        String programPdf,
        /** Картинки страниц PDF по порядку – их показываем на странице тура */
        List<String> programPages
) {
}
