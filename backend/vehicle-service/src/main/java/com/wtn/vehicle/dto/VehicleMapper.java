package com.wtn.vehicle.dto;

import com.wtn.vehicle.dto.VehicleDtos.*;
import com.wtn.vehicle.entity.Vehicle;
import java.util.Locale;

public final class VehicleMapper {
    private VehicleMapper() {}

    public static void apply(Details input, Vehicle vehicle) {
        String registration = input.registrationNumber().replace("-", "").replace(" ", "").toUpperCase(Locale.ROOT);
        vehicle.edit(input.vehicleName().strip(), input.vehicleType().strip(), registration,
            input.pricePerDay(), input.availabilityStatus());
    }

    public static View view(Vehicle v) {
        return new View(v.getVehicleId().toString(), v.getVehicleName(), v.getVehicleType(),
            v.getRegistrationNumber(), v.getPricePerDay().toPlainString(), v.getCurrency(),
            v.getAvailabilityStatus(), v.getVersion());
    }
}
