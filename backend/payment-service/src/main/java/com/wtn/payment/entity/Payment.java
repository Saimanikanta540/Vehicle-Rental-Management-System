package com.wtn.payment.entity;

import com.wtn.payment.dto.PaymentDtos.View;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name="payments")
public class Payment {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long paymentId;
    private long bookingId;
    private long customerId;
    @Column(precision=10,scale=2)
    private BigDecimal amount;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(length=3)
    private String currency;
    private String paymentMethod;
    private String paymentStatus;
    private String providerRef;
    private String failureCode;
    private LocalDateTime transactionDate;
    private LocalDateTime updatedAt;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(length=36)
    private String correlationId;
    @Version private long version;

    protected Payment() {}

    public Payment(long booking, long customer, BigDecimal amount, String correlation, LocalDateTime now) {
        bookingId = booking;
        customerId = customer;
        this.amount = amount;
        currency = "INR";
        paymentMethod = "SIMULATED";
        correlationId = correlation;
        paymentStatus = "PROCESSING";
        transactionDate = updatedAt = now;
    }

    public void settle(boolean decline) {
        providerRef = "SIM-" + paymentId;
        paymentStatus = decline ? "FAILED" : "SUCCESSFUL";
        failureCode = decline ? "DECLINED" : null;
    }

    public void reversed(LocalDateTime now) { updatedAt = now; }
    public long customerId() { return customerId; }
    public long version() { return version; }

    public View view(String refund) {
        return new View(paymentId.toString(), Long.toString(bookingId), amount.toPlainString(), currency,
            paymentMethod, paymentStatus, transactionDate.toInstant(ZoneOffset.UTC), refund);
    }
}
