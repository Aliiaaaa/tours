package com.kettik.repository;

import com.kettik.entity.BookingEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface BookingEventRepository extends JpaRepository<BookingEvent, Long> {

    List<BookingEvent> findByBookingIdOrderByCreatedAtAscIdAsc(Long bookingId);

    /** События за период – для отчёта. */
    List<BookingEvent> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);

    /** Перед удалением броней (тур или дата удаляются) убираем и их историю. */
    @Modifying
    @Query("delete from BookingEvent e where e.booking.id in "
            + "(select b.id from Booking b where b.tripDate.tour.id = :tourId)")
    int deleteAllByTourId(@Param("tourId") Long tourId);

    @Modifying
    @Query("delete from BookingEvent e where e.booking.id in (select b.id from Booking b where b.tripDate.id = :tripDateId)")
    int deleteAllByTripDateId(@Param("tripDateId") Long tripDateId);
}
