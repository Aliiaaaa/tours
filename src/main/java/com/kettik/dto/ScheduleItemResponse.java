package com.kettik.dto;

import com.kettik.entity.Country;
import com.kettik.entity.TourKind;
import com.kettik.entity.TripStatus;

/** Строка в «Расписании на неделю»: что выезжает в выбранный день. */
public record ScheduleItemResponse(
        Long tripDateId,
        Long tourId,
        String tourName,
        Country country,
        TourKind kind,
        Integer price,
        int availableSeats,
        TripStatus status,
        int peopleToGo
) {
}
