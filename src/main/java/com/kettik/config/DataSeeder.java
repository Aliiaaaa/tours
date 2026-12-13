package com.kettik.config;

import com.kettik.entity.Country;
import com.kettik.entity.Organizer;
import com.kettik.entity.Tour;
import com.kettik.entity.TourKind;
import com.kettik.entity.TripDate;
import com.kettik.repository.OrganizerRepository;
import com.kettik.repository.TourRepository;
import com.kettik.repository.TripDateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * При первом запуске заполняет пустую базу турами из дизайна Kettik,
 * чтобы сразу было что смотреть. Отключается в application.properties: kettik.seed-data=false
 */
@Component
@ConditionalOnProperty(name = "kettik.seed-data", havingValue = "true")
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private static final List<String> TRANSFER_GUIDE = List.of("Трансфер", "Услуги гида");
    private static final List<String> FULL = List.of("Трансфер", "Питание", "Проживание", "Услуги гида");

    private final OrganizerRepository organizerRepository;
    private final TourRepository tourRepository;
    private final TripDateRepository tripDateRepository;
    private final Clock clock;

    public DataSeeder(OrganizerRepository organizerRepository,
                      TourRepository tourRepository,
                      TripDateRepository tripDateRepository,
                      Clock clock) {
        this.organizerRepository = organizerRepository;
        this.tourRepository = tourRepository;
        this.tripDateRepository = tripDateRepository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (organizerRepository.count() > 0) {
            return; // база уже заполнена
        }
        log.info("Заполняю базу примерами туров Kettik...");
        LocalDate today = LocalDate.now(clock);

        Organizer kettik = organizerRepository.save(
                new Organizer("Kettik", "+996 555 000 000", "@kettik.kg"));

        // Однодневные туры: выезжают по определённым дням недели
        weekly(tour(kettik, "Ала-Арча", Country.KG, TourKind.ONE_DAY, 1, 1100, null,
                        "Чуйская область, 40 км от Бишкека",
                        "Национальный парк рядом с Бишкеком: ущелье, ели и вид на ледники.", TRANSFER_GUIDE),
                today, 18, Set.of(DayOfWeek.values()));
        weekly(tour(kettik, "Подвесной мост", Country.KG, TourKind.ONE_DAY, 1, 1800, null,
                        "Чуйская область", "Прогулка по горному ущелью к подвесному мосту.", TRANSFER_GUIDE),
                today, 18, Set.of(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));
        weekly(tour(kettik, "Каньоны и Иссык-Куль", Country.KG, TourKind.ONE_DAY, 1, 2200, null,
                        "Иссык-Кульская область",
                        "Красные каньоны южного берега и выезд к Иссык-Кулю за один день.", TRANSFER_GUIDE),
                today, 18, Set.of(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));
        weekly(tour(kettik, "Конная прогулка", Country.KG, TourKind.ONE_DAY, 1, 2990, null,
                        "Чуйская область", "Однодневный тур верхом по горным пастбищам.",
                        List.of("Трансфер", "Лошади", "Услуги гида")),
                today, 10, Set.of(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));
        weekly(tour(kettik, "Алматы за 1 день", Country.KZ, TourKind.ONE_DAY, 1, 2990, null,
                        "Алматы, Казахстан", "Однодневная поездка в Алматы.", TRANSFER_GUIDE),
                today, 18, Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));

        // Многодневные туры: несколько конкретных дат
        dates(tour(kettik, "Сары-Челек", Country.KG, TourKind.MULTI_DAY, 3, 8990, 11000,
                        "Джалал-Абадская область",
                        "Биосферный заповедник и горное озеро среди орехово-плодовых лесов на западе Кыргызстана.",
                        List.of("Трансфер", "Питание", "Проживание", "Услуги гида", "Входные билеты")),
                today, 15, 10, 24, 38);
        dates(tour(kettik, "Кель-Суу", Country.KG, TourKind.MULTI_DAY, 3, 10500, 12500,
                        "Нарынская область",
                        "Бирюзовое озеро в скальном каньоне у границы с Китаем. Маршрут Бишкек — Нарын — Кель-Суу.",
                        List.of("Трансфер", "Питание", "Проживание в юртах", "Услуги гида")),
                today, 15, 17, 31);
        dates(tour(kettik, "Ташкент и Самарканд", Country.UZ, TourKind.MULTI_DAY, 3, 15500, null,
                        "Узбекистан", "Ташкент и Самарканд за три дня.",
                        List.of("Трансфер", "Проживание", "Услуги гида")),
                today, 20, 12, 26);
        // Тур с ценой «по запросу» — его можно только обсудить с менеджером
        tour(kettik, "Каракол: горнолыжный тур", Country.KG, TourKind.MULTI_DAY, 3, null, null,
                "Каракол, Иссык-Кульская область",
                "Три дня и две ночи на склонах Каракола. Сейчас идут предпродажи.", FULL);

        log.info("Готово: туров в базе — {}", tourRepository.count());
    }

    /**
     * Условия выезда как в турфирме: туры в Узбекистан и Казахстан — с фиксированными датами,
     * едут при любом наборе; туры по Кыргызстану — «под набор» с минимумом группы.
     */
    private Tour tour(Organizer organizer, String name, Country country, TourKind kind, int days,
                      Integer price, Integer oldPrice, String place, String description, List<String> included) {
        Tour tour = new Tour(organizer, name, country, kind, days, price, oldPrice, place, description, included);
        if (country == Country.KG) {
            tour.setDepartureRules(false, kind == TourKind.ONE_DAY ? 8 : 6);
        } else {
            tour.setDepartureRules(true, 1);
        }
        return tourRepository.save(tour);
    }

    /** Даты на ближайшие 3 недели по выбранным дням недели. */
    private void weekly(Tour tour, LocalDate from, int capacity, Set<DayOfWeek> days) {
        for (int i = 1; i <= 21; i++) {
            LocalDate date = from.plusDays(i);
            if (days.contains(date.getDayOfWeek())) {
                tripDateRepository.save(new TripDate(tour, date, capacity));
            }
        }
    }

    /** Даты через указанное количество дней от сегодня. */
    private void dates(Tour tour, LocalDate from, int capacity, int... offsets) {
        for (int offset : offsets) {
            tripDateRepository.save(new TripDate(tour, from.plusDays(offset), capacity));
        }
    }
}
