package com.kettik.ai;

import com.kettik.dto.TourSummaryResponse;
import com.kettik.entity.Country;
import com.kettik.entity.TourKind;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class KeywordMatcherTest {

    private static TourSummaryResponse tour(long id, String name, Country country, TourKind kind, Integer price, Integer seats) {
        return new TourSummaryResponse(id, name, country, kind, 1, price, null, null, "Kettik",
                seats == null ? null : LocalDate.of(2027, 3, 6), seats, null);
    }

    private final List<TourSummaryResponse> tours = List.of(
            tour(1, "Ала-Арча", Country.KG, TourKind.ONE_DAY, 1100, 18),
            tour(2, "Подвесной мост", Country.KG, TourKind.ONE_DAY, 1800, 2),
            tour(5, "Алматы за 1 день", Country.KZ, TourKind.ONE_DAY, 2990, 18),
            tour(6, "Сары-Челек", Country.KG, TourKind.MULTI_DAY, 8990, 15),
            tour(9, "Каракол", Country.KG, TourKind.MULTI_DAY, null, null));

    @Test
    void parse_understandsCountryKindBudgetAndPeople() {
        KeywordMatcher.Criteria c = KeywordMatcher.parse("Однодневный тур в Казахстан до 3 000 сом, нас 2");

        assertThat(c.country()).isEqualTo(Country.KZ);
        assertThat(c.kind()).isEqualTo(TourKind.ONE_DAY);
        assertThat(c.maxPrice()).isEqualTo(3000);
        assertThat(c.people()).isEqualTo(2);
    }

    @Test
    void parse_daysAreNotPeople() {
        KeywordMatcher.Criteria c = KeywordMatcher.parse("нас трое, хотим на 3 дня в горы");

        assertThat(c.people()).isEqualTo(3);
        assertThat(c.kind()).isEqualTo(TourKind.MULTI_DAY);
    }

    @Test
    void match_filtersByBudgetAndSeats_andSortsByPrice() {
        List<TourSummaryResponse> found = KeywordMatcher.match("однодневный до 2000 сом, нас трое", tours, 3);

        // Подвесной мост дешевле 2000, но там всего 2 места — на троих не подходит
        assertThat(found).extracting(TourSummaryResponse::name).containsExactly("Ала-Арча");
    }

    @Test
    void match_skipsToursWithoutPriceOrDates() {
        List<TourSummaryResponse> found = KeywordMatcher.match("многодневный тур по Кыргызстану", tours, 3);

        assertThat(found).extracting(TourSummaryResponse::name).containsExactly("Сары-Челек");
    }
}
