package com.wtn.booking.controller;

import com.wtn.booking.dto.BookingDtos.*;
import com.wtn.booking.entity.Booking.Status;
import com.wtn.booking.service.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.time.LocalDate;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
public class BookingController {
    private final BookingService service;
    private final FleetGates gates;

    public BookingController(BookingService service, FleetGates gates) {
        this.service = service;
        this.gates = gates;
    }

    @PostMapping("/api/bookings/quote")
    public Quote quote(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Window window) {
        return service.quote(jwt, window);
    }

    @PostMapping("/api/bookings")
    public ResponseEntity<View> create(@AuthenticationPrincipal Jwt jwt, @RequestHeader("Idempotency-Key") UUID key,
                                       @Valid @RequestBody Create input) {
        var view = service.create(jwt, key, input);
        return ResponseEntity.created(URI.create("/api/bookings/" + view.bookingId())).body(view);
    }

    @PostMapping("/api/bookings/{id}/feedback")
    public ResponseEntity<Feedback> feedback(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
            @RequestHeader("Idempotency-Key") UUID key, @Valid @RequestBody FeedbackInput input) {
        var feedback = service.feedback(jwt, id, key, input);
        return ResponseEntity.created(URI.create("/api/bookings/" + id)).body(feedback);
    }

    @GetMapping("/api/bookings/reports/summary")
    public Summary summary(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return service.summary(from, to);
    }

    @GetMapping("/api/bookings/{id}")
    public View get(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id) {
        return service.get(jwt, id);
    }

    @GetMapping("/api/bookings/customer/{id}")
    public Results history(@PathVariable @Positive Long id, @RequestParam(required=false) Status status,
                           @RequestParam(defaultValue="0") @Min(0) @Max(21474835) int page,
                           @RequestParam(defaultValue="20") @Min(1) @Max(100) int size) {
        return service.history(id, status, page, size);
    }

    @GetMapping("/api/bookings")
    public Results schedule(@RequestParam(required=false) @Positive Long vehicleId,
                            @RequestParam(required=false) LocalDate from, @RequestParam(required=false) LocalDate to,
                            @RequestParam(required=false) Status status,
                            @RequestParam(defaultValue="0") @Min(0) @Max(21474835) int page,
                            @RequestParam(defaultValue="20") @Min(1) @Max(100) int size) {
        return service.schedule(vehicleId, from, to, status, page, size);
    }

    @PutMapping("/api/bookings/{id}/pickup")
    public View pickup(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
                       @RequestHeader("Idempotency-Key") UUID key, @Valid @RequestBody HandoverInput input) {
        return service.pickup(jwt, id, key, input);
    }

    @PutMapping("/api/bookings/{id}/return")
    public View recordReturn(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
                             @RequestHeader("Idempotency-Key") UUID key, @Valid @RequestBody HandoverInput input) {
        return service.recordReturn(jwt, id, key, input);
    }

    @PutMapping("/api/bookings/{id}/cancel")
    public View cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
                       @RequestHeader("Idempotency-Key") UUID key, @Valid @RequestBody Cancel input) {
        return service.cancel(jwt, id, key, input);
    }

    @GetMapping("/internal/bookings/{id}")
    public View payable(@PathVariable @Positive long id) {
        return service.snapshot(id);
    }

    @PostMapping("/internal/availability")
    public List<Long> availability(@Valid @RequestBody Availability input) {
        return service.unavailable(input);
    }

    @PutMapping("/internal/gates/{id}/freeze")
    public Gate freeze(@PathVariable @Positive long id, @Valid @RequestBody Freeze input) {
        return gates.freeze(id, input);
    }

    @PutMapping("/internal/gates/{id}/finish")
    public Gate finish(@PathVariable @Positive long id, @Valid @RequestBody Finish input) {
        return gates.finish(id, input);
    }
}
