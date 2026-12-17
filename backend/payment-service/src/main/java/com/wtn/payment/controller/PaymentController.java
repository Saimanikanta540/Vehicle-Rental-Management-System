package com.wtn.payment.controller;

import com.wtn.payment.dto.PaymentDtos.*;
import com.wtn.payment.service.PaymentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentService payments;

    public PaymentController(PaymentService payments) { this.payments = payments; }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public View pay(@AuthenticationPrincipal Jwt jwt, @RequestHeader("Idempotency-Key") UUID key,
                    @Valid @RequestBody Request request) {
        return payments.pay(jwt, key, request);
    }

    @GetMapping("/{id}")
    public View get(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id) {
        return payments.get(jwt, id);
    }

    @GetMapping("/{id}/invoice")
    public Invoice invoice(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id) {
        return payments.invoice(jwt, id);
    }
}
