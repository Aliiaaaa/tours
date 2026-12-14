package com.kettik.repository;

import com.kettik.entity.TripDate;
import com.kettik.entity.TripStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TripDateRepository extends JpaRepository<TripDate, Long> {

    /** Все будущие даты одного тура, по порядку. */
    List<TripDate> findByTourIdAndDepartureDateGreaterThanEqualOrderByDepartureDateAsc(Long tourId, LocalDate from);

    List<TripDate> findByTourId(Long tourId);

    boolean existsByTourIdAndDepartureDate(Long tourId, LocalDate departureDate);

    /** Всё, что выезжает в конкретный день — для «Расписания на неделю». */
    @Query("""
            select d from TripDate d
            join fetch d.tour t
            where d.departureDate = :date
              and t.published = true
            order by t.name
            """)
    List<TripDate> findScheduleForDay(@Param("date") LocalDate date);

    /** Все выезды в промежутке дат вместе с турами — для каталога ИИ-помощника. */
    @Query("""
            select d from TripDate d
            join fetch d.tour t
            where d.departureDate between :from and :to
            order by d.departureDate
            """)
    List<TripDate> findUpcomingWithTours(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /**
     * Берём дату выезда с блокировкой строки в базе.
     * Если два человека одновременно бронируют последнее место,
     * второй подождёт, пока первый закончит, — и места не «продадутся» дважды.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from TripDate d where d.id = :id")
    Optional<TripDate> findByIdForUpdate(@Param("id") Long id);

    /** Выезды на конкретный день с нужным статусом (для напоминаний «завтра выезд»). */
    List<TripDate> findByDepartureDateAndStatus(LocalDate departureDate, TripStatus status);
}
