package com.kettik.repository;

import com.kettik.entity.Country;
import com.kettik.entity.Tour;
import com.kettik.entity.TourKind;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TourRepository extends JpaRepository<Tour, Long> {

    /**
     * Фильтр как на главной странице Kettik: по стране и по формату.
     * Если параметр null — фильтр по нему не применяется.
     */
    @Query("""
            select t from Tour t
            where (:country is null or t.country = :country)
              and (:kind is null or t.kind = :kind)
            order by t.name
            """)
    List<Tour> search(@Param("country") Country country, @Param("kind") TourKind kind);
}
