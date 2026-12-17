package com.wtn.booking.entity;

import com.wtn.booking.dto.BookingDtos.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "bookings")
public class Booking {
    public enum Status { PENDING_PAYMENT, CONFIRMED, CANCELLED, EXPIRED, PICKED_UP, RETURNED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long bookingId;
    private Long paymentId;
    private long customerId;
    private long vehicleId;
    private LocalDate pickupDate;
    private LocalDate returnDate;
    private int days;
    @Column(precision=10, scale=2)
    private BigDecimal dailyRate;
    @Column(precision=10, scale=2)
    private BigDecimal totalAmount;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(length=3)
    private String currency;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    private Status bookingStatus;
    private LocalDateTime expiresAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime cancelledAt;
    private String reason;
    @Version private long version;

    protected Booking() {}

    public Booking(long customerId, Quote quote, LocalDateTime now, long holdMinutes) {
        this.customerId = customerId;
        vehicleId = Long.parseLong(quote.vehicleId());
        pickupDate = quote.pickupDate();
        returnDate = quote.returnDate();
        days = quote.days();
        dailyRate = new BigDecimal(quote.dailyRate());
        totalAmount = new BigDecimal(quote.totalAmount());
        currency = quote.currency();
        bookingStatus = Status.PENDING_PAYMENT;
        createdAt = updatedAt = now;
        expiresAt = now.plusMinutes(holdMinutes);
    }

    public long customerId() { return customerId; }
    public long vehicleId() { return vehicleId; }

    public View view(LocalDateTime now) {
        Status current = bookingStatus == Status.PENDING_PAYMENT && !expiresAt.isAfter(now)
            ? Status.EXPIRED : bookingStatus;
        return new View(bookingId.toString(), Long.toString(customerId), Long.toString(vehicleId),
            pickupDate, returnDate, days, dailyRate.toPlainString(), currency, totalAmount.toPlainString(),
            current, expiresAt.toInstant(ZoneOffset.UTC), paymentId == null ? null : paymentId.toString(), version);
    }
}
