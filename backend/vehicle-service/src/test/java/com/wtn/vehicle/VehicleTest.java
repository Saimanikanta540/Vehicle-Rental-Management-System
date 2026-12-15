package com.wtn.vehicle;

import com.wtn.vehicle.dto.VehicleDtos.Create;
import com.wtn.vehicle.dto.VehicleMapper;
import com.wtn.vehicle.entity.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VehicleTest {
    @Test
    void normalizesRegistrationAndPreservesMoney() {
        Vehicle vehicle = new Vehicle();
        VehicleMapper.apply(new Create(" Creta ", " SUV ", "ap-39 ab1234",
            new BigDecimal("2500.1"), VehicleStatus.AVAILABLE), vehicle);
        assertEquals("AP39AB1234", vehicle.getRegistrationNumber());
        assertEquals("Creta", vehicle.getVehicleName());
        assertEquals(new BigDecimal("2500.10"), vehicle.getPricePerDay());
    }

    @Test
    void retirementCannotBeUndone() {
        Vehicle vehicle = new Vehicle();
        vehicle.retire();
        assertThrows(IllegalStateException.class, () -> vehicle.changeStatus(VehicleStatus.AVAILABLE));
        assertEquals(VehicleStatus.RETIRED, vehicle.getAvailabilityStatus());
    }
}
