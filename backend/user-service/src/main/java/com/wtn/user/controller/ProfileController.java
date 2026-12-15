package com.wtn.user.controller;

import com.wtn.user.dto.ProfileDtos.*;
import com.wtn.user.service.ProfileService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
public class ProfileController {
    private final ProfileService profiles;

    public ProfileController(ProfileService profiles) {
        this.profiles = profiles;
    }

    @PutMapping("/internal/profiles/{id}")
    public ResponseEntity<Void> create(@PathVariable @Positive long id, @Valid @RequestBody Create request) {
        profiles.provision(id, request);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/users/{id}")
    public ResponseEntity<View> get(@PathVariable @Positive long id, @AuthenticationPrincipal Jwt caller) {
        return profiles.get(id, caller).map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.accepted().header("Retry-After", "60").build());
    }

    @PutMapping("/api/users/{id}")
    public View update(@PathVariable @Positive long id, @Valid @RequestBody Update request,
                       @AuthenticationPrincipal Jwt caller) {
        return profiles.update(id, request, caller);
    }
}
