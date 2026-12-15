package com.wtn.auth.controller;

import com.wtn.auth.dto.AuthDtos.*;
import com.wtn.auth.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class AuthController {
    private static final Logger log = LoggerFactory.getLogger(AuthController.class);
    private final AuthService auth;
    private final Map<String, Integer> attempts = new HashMap<>();
    private long minute;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/api/auth/register")
    public ResponseEntity<Registration> register(@Valid @RequestBody Register input,
            @RequestHeader("Idempotency-Key") UUID key) {
        Registration result = auth.register(input, key);
        return ResponseEntity.created(URI.create("/api/auth/accounts/" + result.userId())).body(result);
    }

    @GetMapping("/internal/accounts/{id}/access")
    public Access access(@PathVariable long id) {
        return auth.access(id);
    }

    @PostMapping("/api/auth/login")
    public ResponseEntity<Token> login(@Valid @RequestBody Login input, HttpServletRequest request) {
        checkLimit(request.getRemoteAddr(), input.email());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(auth.login(input));
    }

    // Single-instance classroom limit. Discard counters at each minute boundary.
    private synchronized void checkLimit(String address, String email) {
        long current = System.currentTimeMillis() / 60_000;
        if (minute != current) {
            minute = current;
            attempts.clear();
        }
        if (attempts.merge("ip/" + address, 1, Integer::sum) > 30
                || attempts.merge("email/" + email, 1, Integer::sum) > 10) {
            log.warn("Login rate limit exceeded");
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Try again in one minute");
        }
    }
}
