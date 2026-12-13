package com.kettik.repository;

import com.kettik.entity.Booking;
import com.kettik.entity.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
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

    /** Брони без аккаунта — их привязываем к клиенту, когда он подтвердит номер. */
    List<Booking> findByCustomerIsNull();

    long countByTripDateIdAndStatusIn(Long tripDateId, Collection<BookingStatus> statuses);
}
