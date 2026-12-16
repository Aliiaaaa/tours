package com.kettik.dto;

import com.kettik.entity.Country;
import com.kettik.entity.TourKind;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalTime;
import java.util.List;

/**
 * Админ создаёт или меняет тур. price = null означает «цена по запросу».
 * guaranteedDeparture = true — едет при любом наборе (например, Узбекистан с фиксированными датами);
 * иначе тур «под набор», и выезд подтверждается, когда наберётся minGroupSize человек.
 */
public record CreateTourRequest(
        @NotBlank(message = "Укажите название тура")
        @Size(max = 150)
        String name,

        @NotNull(message = "Укажите страну")
        Country country,

        @NotNull(message = "Укажите формат тура")
        TourKind kind,

        @Min(value = 1, message = "Тур длится минимум 1 день")
        int durationDays,

        @Positive(message = "Цена должна быть больше нуля")
        Integer price,

        @Positive(message = "Старая цена должна быть больше нуля")
        Integer oldPrice,

        @Size(max = 200)
        String place,

        @Size(max = 2000)
        String description,

        List<String> included,

        Boolean guaranteedDeparture,

        @Min(value = 1, message = "Минимум группы — хотя бы 1 человек")
        @Max(value = 100, message = "Минимум группы — не больше 100")
        Integer minGroupSize,

        /** Время сбора, например 07:00 (необязательно) */
        LocalTime meetingTime,

        /** Место сбора (необязательно) */
        @Size(max = 200, message = "Место сбора — до 200 символов")
        String meetingPoint,

        /** Что не входит в стоимость (необязательно) */
        @Size(max = 30, message = "Пунктов «Не входит» – не больше 30")
        List<@Size(max = 200, message = "Пункт «Не входит» – до 200 символов") String> notIncluded,

        /** Ссылка на место сбора в 2ГИС (необязательно) */
        @Size(max = 500, message = "Ссылка на карту – до 500 символов")
        @Pattern(regexp = "^\\s*$|^\\s*https?://\\S+\\s*$", message = "Ссылка на карту должна начинаться с https://")
        String mapUrl
) {
}
