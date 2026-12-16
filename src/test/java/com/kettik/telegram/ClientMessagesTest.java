package com.kettik.telegram;

import com.kettik.entity.Country;
import com.kettik.entity.Organizer;
import com.kettik.entity.Tour;
import com.kettik.entity.TourKind;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ClientMessagesTest {

    private static Tour tour() {
        return new Tour(new Organizer("Организатор", null, null), "Чункурчак", Country.KG, TourKind.ONE_DAY, 1,
                2100, null, null, null, List.of());
    }

    @Test
    void meetingLines_timePlaceAndMap() {
        Tour tour = tour();
        tour.setMeeting(LocalTime.of(7, 0), "ЖД вокзал Бишкек-2");
        tour.setMapUrl("https://2gis.kg/bishkek/geo/1");

        assertThat(ClientMessages.meetingLines(tour))
                .isEqualTo("📍 Сбор: 07:00, ЖД вокзал Бишкек-2\n🗺 На карте: https://2gis.kg/bishkek/geo/1\n");
    }

    @Test
    void meetingLines_emptyWhenNothingFilled() {
        assertThat(ClientMessages.meetingLines(tour())).isEmpty();
    }
}
