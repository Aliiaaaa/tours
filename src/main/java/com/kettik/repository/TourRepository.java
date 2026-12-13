package com.kettik.repository;

import com.kettik.entity.Country;
import com.kettik.entity.Tour;
import com.kettik.entity.TourKind;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface TourRepository extends JpaRepository<Tour, Long> {

    /**
     * Фильтр как на главной странице Kettik: по стране и по формату. Если параметр null — фильтр не применяется.
     * Клиентам показываем только туры, которые можно купить: опубликованные и с выездом сегодня или позже
     * (отменённые выезды не считаются). Туры «цена по запросу» показываем всегда — у них дат может не быть.
     * Тур без будущих дат пропадает сам и вернётся, когда админ добавит новые даты. Брони при этом не трогаем.
     */
    @Query("""
            select t from Tour t
            where t.published = true
              and (:country is null or t.country = :country)
              and (:kind is null or t.kind = :kind)
              and (t.price is null or exists (
                    select d.id from TripDate d
                    where d.tour = t
                      and d.departureDate >= :today
                      and d.status <> com.kettik.entity.TripStatus.CANCELLED))
            order by t.name
            """)
    List<Tour> search(@Param("country") Country country, @Param("kind") TourKind kind, @Param("today") LocalDate today);

    /** Все туры, которые сейчас видны клиентам (для ИИ-помощника). */
    default List<Tour> findVisible(LocalDate today) {
        return search(null, null, today);
    }

    /** Для админки: все туры, включая черновики. */
    List<Tour> findAllByOrderByNameAsc();

}
