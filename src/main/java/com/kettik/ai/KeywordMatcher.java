package com.kettik.ai;

import com.kettik.dto.TourSummaryResponse;
import com.kettik.entity.Country;
import com.kettik.entity.TourKind;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Простой подбор туров без ИИ — по ключевым словам.
 * Работает, когда API-ключ не задан или модель недоступна, чтобы помощник никогда не «молчал».
 */
final class KeywordMatcher {

    // Число вида 3000 или «3 000» (с пробелом между тысячами)
    private static final String NUMBER = "(\\d{1,3}(?:\\s\\d{3})+|\\d+)";
    private static final Pattern BUDGET = Pattern.compile("(?:до|не дороже|максимум|бюджет)\\s*" + NUMBER + "|" + NUMBER + "\\s*(?:сом|som)");
    private static final Pattern PEOPLE = Pattern.compile("нас\\s*(\\d{1,2})|(\\d{1,2})\\s*(?:чел|человек|взросл)");
    private static final List<String[]> PEOPLE_WORDS = List.of(
            new String[]{"двое", "2"}, new String[]{"вдвоём", "2"}, new String[]{"вдвоем", "2"},
            new String[]{"трое", "3"}, new String[]{"втроём", "3"}, new String[]{"втроем", "3"},
            new String[]{"четверо", "4"}, new String[]{"пятеро", "5"});

    record Criteria(Country country, TourKind kind, Integer maxPrice, int people) {
    }

    private KeywordMatcher() {
    }

    static Criteria parse(String rawText) {
        String text = rawText.toLowerCase(Locale.ROOT);

        Country country = null;
        if (text.matches("(?s).*(казах|алмат|kazakh|almaty).*")) country = Country.KZ;
        else if (text.matches("(?s).*(узбек|ташкент|самарканд|бухар|uzbek).*")) country = Country.UZ;
        else if (text.matches("(?s).*(кыргыз|киргиз|иссык|каракол|ала-арч|бишкек|kyrgyz).*")) country = Country.KG;

        TourKind kind = null;
        if (text.matches("(?s).*(однодн|на один день|на 1 день|за один день|за 1 день|одним днём|одним днем).*")) kind = TourKind.ONE_DAY;
        else if (text.matches("(?s).*(многодн|несколько дней|с ночёвкой|с ночевкой|[2-9] дн).*")) kind = TourKind.MULTI_DAY;

        Integer maxPrice = null;
        Matcher budget = BUDGET.matcher(text);
        if (budget.find()) {
            String number = budget.group(1) != null ? budget.group(1) : budget.group(2);
            maxPrice = Integer.parseInt(number.replaceAll("\\s", ""));
        }

        int people = 1;
        Matcher peopleMatcher = PEOPLE.matcher(text);
        if (peopleMatcher.find()) {
            String number = peopleMatcher.group(1) != null ? peopleMatcher.group(1) : peopleMatcher.group(2);
            people = Math.max(1, Integer.parseInt(number));
        } else {
            for (String[] word : PEOPLE_WORDS) {
                if (text.contains(word[0])) {
                    people = Integer.parseInt(word[1]);
                    break;
                }
            }
        }
        return new Criteria(country, kind, maxPrice, people);
    }

    static List<TourSummaryResponse> match(String text, List<TourSummaryResponse> tours, int limit) {
        Criteria c = parse(text);
        return tours.stream()
                .filter(t -> c.country() == null || t.country() == c.country())
                .filter(t -> c.kind() == null || t.kind() == c.kind())
                .filter(t -> c.maxPrice() == null || (t.price() != null && t.price() <= c.maxPrice()))
                .filter(t -> t.nextAvailableSeats() != null && t.nextAvailableSeats() >= c.people())
                .sorted(Comparator.comparing(TourSummaryResponse::price, Comparator.nullsLast(Comparator.naturalOrder())))
                .limit(limit)
                .toList();
    }
}
