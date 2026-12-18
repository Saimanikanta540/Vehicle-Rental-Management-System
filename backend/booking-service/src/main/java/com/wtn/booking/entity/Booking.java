package com.wtn.booking.entity;

import com.wtn.booking.dto.BookingDtos.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "bookings")
@SecondaryTable(name = "handovers", pkJoinColumns = @PrimaryKeyJoinColumn(name = "booking_id"))
@SecondaryTable(name = "feedback", pkJoinColumns = @PrimaryKeyJoinColumn(name = "booking_id"))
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

    @Column(table="handovers") private Long pickupStaffId;
    @Column(table="handovers") private LocalDateTime pickedUpAt;
    @Column(table="handovers", length=500) private String pickupNotes;
    @Column(table="handovers") private Long returnStaffId;
    @Column(table="handovers") private LocalDateTime returnedAt;
    @Column(table="handovers", length=500) private String returnNotes;

    @Column(table="feedback") private Byte rating;
    @Column(table="feedback", length=500) private String comment;
    @Column(table="feedback", name="created_at") private LocalDateTime feedbackCreatedAt;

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

    public void pickup(long actor, LocalDateTime now, String notes) {
        bookingStatus = Status.PICKED_UP;
        pickupStaffId = actor;
        pickedUpAt = updatedAt = now;
        pickupNotes = notes;
    }

    public void recordReturn(long actor, LocalDateTime now, String notes) {
        bookingStatus = Status.RETURNED;
        returnStaffId = actor;
        returnedAt = updatedAt = now;
        returnNotes = notes;
    }

    public View view(LocalDateTime now) {
        return view(now, false);
    }

    public void submitFeedback(FeedbackInput input, LocalDateTime now) {
        rating = (byte) input.rating().intValue();
        comment = input.comment();
        feedbackCreatedAt = now;
    }

    public View view(LocalDateTime now, boolean staff) {
        return view(now, staff, false);
    }

    public View view(LocalDateTime now, boolean staff, boolean owner) {
        Feedback feedback = owner && rating != null
            ? new Feedback(rating, comment, feedbackCreatedAt.toInstant(ZoneOffset.UTC)) : null;
        Handover handover = pickedUpAt == null ? null : new Handover(
            staff ? pickupStaffId.toString() : null, pickedUpAt.toInstant(ZoneOffset.UTC), staff ? pickupNotes : null,
            staff && returnStaffId != null ? returnStaffId.toString() : null,
            returnedAt == null ? null : returnedAt.toInstant(ZoneOffset.UTC), staff ? returnNotes : null);
        Status current = bookingStatus == Status.PENDING_PAYMENT && !expiresAt.isAfter(now)
            ? Status.EXPIRED : bookingStatus;
        return new View(bookingId.toString(), Long.toString(customerId), Long.toString(vehicleId),
            pickupDate, returnDate, days, dailyRate.toPlainString(), currency, totalAmount.toPlainString(),
            current, expiresAt.toInstant(ZoneOffset.UTC), paymentId == null ? null : paymentId.toString(), version, handover, feedback);
    }
}
