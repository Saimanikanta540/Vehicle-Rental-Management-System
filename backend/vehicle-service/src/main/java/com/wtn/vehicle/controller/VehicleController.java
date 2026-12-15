package com.wtn.vehicle.controller;

import com.wtn.vehicle.dto.VehicleDtos.*;
import com.wtn.vehicle.entity.VehicleStatus;
import com.wtn.vehicle.exception.ApiFailure;
import com.wtn.vehicle.service.VehicleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/vehicles")
public class VehicleController {
    private final VehicleService service;

    public VehicleController(VehicleService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<View> create(@Valid @RequestBody Create input,
            @RequestHeader("Idempotency-Key") UUID key) {
        View result = service.create(input, key);
        return ResponseEntity.created(URI.create("/api/vehicles/" + result.vehicleId()))
            .eTag(Long.toString(result.version())).body(result);
    }

    @GetMapping
    public Results list(@RequestParam(defaultValue = "") @Size(max = 100) String q,
            @RequestParam(required = false) @Size(max = 50) String vehicleType,
            @RequestParam(required = false) @Positive @Digits(integer = 8, fraction = 2) BigDecimal maxPrice,
            @RequestParam(defaultValue = "AVAILABLE") VehicleStatus availabilityStatus,
            @RequestParam(defaultValue = "0") @Min(0) @Max(21474835) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) String pickupDate, @RequestParam(required = false) String returnDate) {
        rejectDates(pickupDate, returnDate);
        return service.list(q, vehicleType, maxPrice, availabilityStatus, page, size);
    }

    @GetMapping("/{id}")
    public ResponseEntity<View> get(@PathVariable @Positive long id,
            @RequestParam(required = false) String pickupDate, @RequestParam(required = false) String returnDate) {
        rejectDates(pickupDate, returnDate);
        return ok(service.get(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<View> update(@PathVariable @Positive long id, @Valid @RequestBody Update input) {
        return ok(service.update(id, input));
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<View> status(@PathVariable @Positive long id, @Valid @RequestBody StatusChange input,
            @RequestHeader("Idempotency-Key") UUID key) {
        return ok(service.changeStatus(id, input, key));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> retire(@PathVariable @Positive long id, @RequestHeader("If-Match") String version) {
        service.retire(id, version);
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<View> ok(View view) {
        return ResponseEntity.ok().eTag(Long.toString(view.version())).body(view);
    }

    private void rejectDates(String pickup, String end) {
        if (pickup != null || end != null) {
            throw new ApiFailure(400, "DATES_UNSUPPORTED", "Date availability requires BookingService");
        }
    }
}
