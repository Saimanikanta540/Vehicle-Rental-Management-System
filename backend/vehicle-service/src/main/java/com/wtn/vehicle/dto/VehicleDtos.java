package com.wtn.vehicle.dto;

import com.wtn.vehicle.entity.VehicleStatus;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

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
                       String pricePerDay, String currency, VehicleStatus availabilityStatus, long version) {}

    public record Results(List<View> items, int page, int size, long total) {}
}
