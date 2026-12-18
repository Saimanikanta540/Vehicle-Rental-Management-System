package com.wtn.vehicle;

import com.wtn.vehicle.dto.VehicleDtos.Create;
import com.wtn.vehicle.dto.VehicleMapper;
import com.wtn.vehicle.entity.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.PageImpl;
import org.springframework.test.util.ReflectionTestUtils;
import com.wtn.vehicle.repository.VehicleRepository;
import com.wtn.vehicle.service.*;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VehicleTest {
    @Test
    void onlyValidNewReturnsUpdateTheLastReturn() {
        var jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);
        var consumer = new VehicleReturnConsumer(jdbc, tools.jackson.databind.json.JsonMapper.builder().build());
        String body = """
            {"eventId":"%s","eventType":"VehicleReturned","producer":"booking-service","schemaVersion":1,
             "correlationId":"%s","aggregateId":"42","aggregateVersion":3,"occurredAt":"2026-12-18T12:00:00Z",
             "data":{"bookingId":"42","customerId":"7","vehicleId":"3","returnedAt":"2026-12-18T12:00:00Z"}}
            """.formatted(java.util.UUID.randomUUID(), java.util.UUID.randomUUID());
        consumer.receive(new org.apache.kafka.clients.consumer.ConsumerRecord<>("test-phase53-events",0,0,"42",
            body.replace("VehicleReturned","BookingConfirmed")));
        assertThrows(IllegalArgumentException.class, () -> consumer.receive(
            new org.apache.kafka.clients.consumer.ConsumerRecord<>("test-phase53-events",0,0,"3",body)));
        verifyNoInteractions(jdbc);
        var record = new org.apache.kafka.clients.consumer.ConsumerRecord<>("test-phase53-events",0,0,"42",body);
        when(jdbc.update(contains("INTO inbox"),anyString(),anyString())).thenReturn(1,0);
        consumer.receive(record);
        consumer.receive(record);
        verify(jdbc).update(contains("INTO last_returns"),any(Object[].class));
        verify(jdbc,never()).update(contains("UPDATE vehicles"),any(Object[].class));
    }

    @Test
    void datedSearchFiltersBeforePagination() {
        var fleet = mock(FleetCoordinator.class);
        var repository = mock(VehicleRepository.class);
        var service = new VehicleService(fleet, repository, null, null);
        var start = LocalDate.now().plusDays(2);
        List<Vehicle> cars = List.of(new Vehicle(), new Vehicle(), new Vehicle());
        for (int i = 0; i < cars.size(); i++) {
            ReflectionTestUtils.setField(cars.get(i), "vehicleId", i + 1L);
            cars.get(i).edit("Creta", "SUV", "AP" + i, BigDecimal.TEN, VehicleStatus.AVAILABLE);
        }
        when(repository.search(eq(""), isNull(), isNull(), eq(VehicleStatus.AVAILABLE), any()))
            .thenReturn(new PageImpl<>(cars));
        when(fleet.unavailable(List.of(1L,2L,3L), start, start.plusDays(1))).thenReturn(Set.of(1L));
        var result = service.datedList("", null, null, VehicleStatus.AVAILABLE, 0, 1, start, start.plusDays(1));
        assertEquals(2, result.total());
        assertEquals("2", result.items().getFirst().vehicleId());
        assertTrue(result.items().getFirst().available());
    }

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
