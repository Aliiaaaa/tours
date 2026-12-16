package com.kettik.dto;

import com.kettik.entity.Country;
import com.kettik.entity.TourKind;

import java.time.LocalTime;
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
        boolean hasBookings,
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
