package com.wtn.vehicle.dto;

import com.wtn.vehicle.entity.VehicleStatus;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class VehicleDtos {
    private VehicleDtos() {}

    public sealed interface Details permits Create, Update {
        String vehicleName();
        String vehicleType();
        String registrationNumber();
        BigDecimal pricePerDay();
        VehicleStatus availabilityStatus();
    }

    public record Create(
        @NotBlank @Size(max = 100) String vehicleName,
        @NotBlank @Size(max = 50) String vehicleType,
        @NotBlank @Size(max = 30) @Pattern(regexp = "[a-zA-Z0-9][a-zA-Z0-9 -]*") String registrationNumber,
        @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal pricePerDay,
        @NotNull VehicleStatus availabilityStatus
    ) implements Details {}

    public record Update(
        @NotBlank @Size(max = 100) String vehicleName,
        @NotBlank @Size(max = 50) String vehicleType,
        @NotBlank @Size(max = 30) @Pattern(regexp = "[a-zA-Z0-9][a-zA-Z0-9 -]*") String registrationNumber,
        @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal pricePerDay,
        @NotNull VehicleStatus availabilityStatus,
        @NotNull @PositiveOrZero Long version
    ) implements Details {}

    public record StatusChange(@NotNull VehicleStatus availabilityStatus,
                               @NotNull @PositiveOrZero Long version) {}

    public record View(String vehicleId, String vehicleName, String vehicleType, String registrationNumber,
                       String pricePerDay, String currency, VehicleStatus availabilityStatus, long version,
                       @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
                       Boolean available) {
        public View(String vehicleId, String vehicleName, String vehicleType, String registrationNumber,
                    String pricePerDay, String currency, VehicleStatus availabilityStatus, long version) {
            this(vehicleId, vehicleName, vehicleType, registrationNumber, pricePerDay, currency, availabilityStatus, version, null);
        }
        public View dated(boolean value) {
            return new View(vehicleId, vehicleName, vehicleType, registrationNumber, pricePerDay, currency,
                availabilityStatus, version, value);
        }
    }
    public record Finish(UUID token, boolean committed, long resultingVersion, boolean blocked) {}

    public record Results(List<View> items, int page, int size, long total) {}
}
