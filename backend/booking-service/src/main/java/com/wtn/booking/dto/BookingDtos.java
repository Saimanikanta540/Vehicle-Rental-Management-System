package com.wtn.booking.dto;

import com.wtn.booking.entity.Booking.Status;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

public final class BookingDtos {
    private BookingDtos() {}

    public record Window(@Positive long vehicleId, @NotNull LocalDate pickupDate, @NotNull LocalDate returnDate) {}
    public record Create(@Positive long vehicleId, @NotNull LocalDate pickupDate, @NotNull LocalDate returnDate,
                         @NotNull @Positive @Digits(integer=8, fraction=2) BigDecimal expectedDailyRate,
                         @NotBlank String currency) {
        public Window window() { return new Window(vehicleId, pickupDate, returnDate); }
    }
    public record Cancel(@NotBlank @Size(max=80) String reason) {}
    public record Quote(String vehicleId, LocalDate pickupDate, LocalDate returnDate, int days,
                        String dailyRate, String currency, String totalAmount) {}
    public record HandoverInput(@Size(max=500) String notes) {}
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record Handover(String pickupStaffId, Instant pickedUpAt, String pickupNotes,
                           String returnStaffId, Instant returnedAt, String returnNotes) {}
    public record FeedbackInput(@NotNull tools.jackson.databind.JsonNode rating, @Size(max=500) String comment) {
        // Reject numeric strings and fractions before Jackson can coerce them to an integer.
        @AssertTrue(message="rating must be an integer from 1 to 5")
        @com.fasterxml.jackson.annotation.JsonIgnore
        public boolean isValidRating() {
            return rating != null && rating.isIntegralNumber() && rating.canConvertToInt()
                && rating.intValue() >= 1 && rating.intValue() <= 5;
        }
    }
    public record Feedback(int rating, String comment, Instant createdAt) {}
    public record Summary(LocalDate from, LocalDate to, long total, Map<Status,Long> counts) {}
    public record View(String bookingId, String customerId, String vehicleId, LocalDate pickupDate,
                       LocalDate returnDate, int days, String dailyRate, String currency, String totalAmount,
                       Status bookingStatus, Instant expiresAt, String paymentId, long version, Handover handover,
                       @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
                       Feedback feedback) {}
    public record Results(List<View> items, int page, int size, long total) {}

    public record Availability(@NotEmpty @Size(max=500) List<@NotNull @Positive Long> vehicleIds,
                               @NotNull LocalDate pickupDate, @NotNull LocalDate returnDate) {}
    public record Freeze(@NotNull UUID operationId, @NotNull @PositiveOrZero Long expectedVersion,
                         @NotNull Boolean blocked) {}
    public record Finish(@NotNull UUID token, @NotNull Boolean committed,
                         @NotNull @PositiveOrZero Long resultingVersion, @NotNull Boolean blocked) {}
    public record Gate(UUID token, String state) {}
}
