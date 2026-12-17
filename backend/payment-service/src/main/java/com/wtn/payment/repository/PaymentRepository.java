package com.wtn.payment.repository;

import com.wtn.payment.entity.Payment;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;

public interface PaymentRepository extends JpaRepository<Payment,Long> {
    Optional<Payment> findByBookingId(long bookingId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.paymentId=:id")
    Optional<Payment> lock(long id);

    @Query(value="SELECT UTC_TIMESTAMP(6)", nativeQuery=true)
    LocalDateTime now();
}
