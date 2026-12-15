package com.kettik.repository;

import com.kettik.entity.Booking;
import com.kettik.entity.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.time.Instant;
import java.util.List;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    List<Booking> findAllByOrderByCreatedAtDesc();

    List<Booking> findByStatusOrderByCreatedAtDesc(BookingStatus status);

    /** Брони на конкретный выезд с нужными статусами (например, все «живые» — при отмене выезда). */
    List<Booking> findByTripDateIdAndStatusIn(Long tripDateId, Collection<BookingStatus> statuses);

    /** Есть ли хоть одна бронь на этот выезд (тогда дату нельзя удалить). */
    boolean existsByTripDateId(Long tripDateId);

    /** Есть ли хоть одна бронь на любой выезд тура (тогда тур нельзя удалить, только скрыть). */
    boolean existsByTripDate_Tour_Id(Long tourId);

    /** Брони клиента с аккаунтом, новые сверху. */
    List<Booking> findByCustomerIdOrderByCreatedAtDesc(Long customerId);

    /** Неоплаченные брони, у которых прошёл срок оплаты. */
    List<Booking> findByStatusInAndPaymentDeadlineBefore(Collection<BookingStatus> statuses, Instant moment);

    /** Брони без аккаунта — их привязываем к клиенту, когда он подтвердит номер. */
    List<Booking> findByCustomerIsNull();

    /**
     * Есть ли брони, которые нужно хранить: всё, кроме отменённых или просроченных без оплаты.
     * Пока такие есть, тур (или дату) удалить нельзя – только скрыть.
     */
    @Query("select count(b) > 0 from Booking b where b.tripDate.tour.id = :tourId"
            + " and not (b.status in :free and b.paidAmount = 0)")
    boolean existsKeptByTourId(@Param("tourId") Long tourId, @Param("free") Collection<BookingStatus> free);

    @Query("select count(b) > 0 from Booking b where b.tripDate.id = :tripDateId"
            + " and not (b.status in :free and b.paidAmount = 0)")
    boolean existsKeptByTripDateId(@Param("tripDateId") Long tripDateId, @Param("free") Collection<BookingStatus> free);

    /** Удалить все брони тура (вызываем, только когда остались одни отменённые без оплаты). */
    @Modifying
    @Query("delete from Booking b where b.tripDate.id in (select d.id from TripDate d where d.tour.id = :tourId)")
    int deleteAllByTourId(@Param("tourId") Long tourId);

    @Modifying
    @Query("delete from Booking b where b.tripDate.id = :tripDateId")
    int deleteAllByTripDateId(@Param("tripDateId") Long tripDateId);

    /** Брони, созданные за период – для отчёта. */
    List<Booking> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);

    long countByTripDateIdAndStatusIn(Long tripDateId, Collection<BookingStatus> statuses);
}
