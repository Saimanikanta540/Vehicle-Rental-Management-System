package com.wtn.booking.repository;

import com.wtn.booking.entity.Booking;
import java.time.*;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    @Query(value = "SELECT UTC_TIMESTAMP(6)", nativeQuery = true)
    LocalDateTime now();

    boolean existsByVehicleIdAndBookingStatus(long vehicleId, Booking.Status bookingStatus);

    String ACTIVE = """
        (booking_status IN ('CONFIRMED','PICKED_UP')
          OR (booking_status='PENDING_PAYMENT' AND expires_at > UTC_TIMESTAMP(6)))
        """;

    @Query(value = """
        SELECT DISTINCT vehicle_id FROM bookings
        WHERE vehicle_id IN (:ids) AND pickup_date < :endDate
          AND (return_date > :startDate OR (booking_status='PICKED_UP'
               AND return_date <= DATE(UTC_TIMESTAMP() + INTERVAL 330 MINUTE)))
          AND
        """ + ACTIVE, nativeQuery = true)
    List<Long> conflicts(List<Long> ids, LocalDate startDate, LocalDate endDate);

    @Query(value = "SELECT COUNT(*) FROM bookings WHERE vehicle_id=:id AND " + ACTIVE, nativeQuery = true)
    long active(long id);

    @Query(value = """
        SELECT DISTINCT vehicle_id FROM bookings WHERE booking_status='PENDING_PAYMENT'
        AND expires_at <= UTC_TIMESTAMP(6) LIMIT 100
        """, nativeQuery = true)
    List<Long> due();

    @Modifying(clearAutomatically = true)
    @Query(value = """
        UPDATE bookings SET booking_status='EXPIRED', version=version+1, updated_at=UTC_TIMESTAMP(6)
        WHERE booking_id=:id AND booking_status='PENDING_PAYMENT' AND expires_at <= UTC_TIMESTAMP(6)
        """, nativeQuery = true)
    int expire(long id);

    @Modifying(clearAutomatically = true)
    @Query(value = """
        UPDATE bookings SET booking_status='CANCELLED', version=version+1, reason=:reason,
          cancelled_at=UTC_TIMESTAMP(6), updated_at=UTC_TIMESTAMP(6)
        WHERE booking_id=:id AND (booking_status='CONFIRMED' OR
          (booking_status='PENDING_PAYMENT' AND expires_at > UTC_TIMESTAMP(6)))
        """, nativeQuery = true)
    int cancel(long id, String reason);

    @Modifying(clearAutomatically = true)
    @Query(value = """
        UPDATE bookings SET booking_status='CONFIRMED', payment_id=:payment, version=version+1,
          updated_at=UTC_TIMESTAMP(6)
        WHERE booking_id=:id AND booking_status='PENDING_PAYMENT' AND expires_at > UTC_TIMESTAMP(6)
        """, nativeQuery = true)
    int confirm(long id, long payment);

    @Query("""
        select b from Booking b where (:customer is null or b.customerId=:customer)
          and (:vehicle is null or b.vehicleId=:vehicle)
          and (:startDate is null or b.pickupDate >= :startDate)
          and (:endDate is null or b.pickupDate < :endDate)
          and (:status is null or (case when b.bookingStatus = PENDING_PAYMENT and b.expiresAt <= :now
            then 'EXPIRED' else cast(b.bookingStatus as string) end) = :status)
        """)
    Page<Booking> search(Long customer, Long vehicle, LocalDate startDate, LocalDate endDate,
                         String status, LocalDateTime now, Pageable page);
}
