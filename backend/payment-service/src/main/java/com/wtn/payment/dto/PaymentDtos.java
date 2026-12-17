package com.wtn.payment.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;

public final class PaymentDtos {
    private PaymentDtos() {}

    public record Request(@Positive long bookingId, @NotNull @Pattern(regexp="SIMULATED") String paymentMethod) {}
    public record View(String paymentId, String bookingId, String amount, String currency, String paymentMethod,
                       String paymentStatus, Instant transactionDate, String refundStatus) {}
    public record Invoice(String invoiceNumber, String paymentId, String bookingId, Instant issuedAt,
                          String amount, String currency, String refundStatus) {}
}
