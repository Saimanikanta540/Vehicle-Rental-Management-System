package com.wtn.notification.controller;

import com.wtn.notification.dto.NotificationDtos.*;
import com.wtn.notification.service.NotificationService;
import jakarta.validation.constraints.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    public Results inbox(@AuthenticationPrincipal Jwt jwt, @RequestParam(required=false) Boolean unread,
                         @RequestParam(defaultValue="0") @Min(0) int page,
                         @RequestParam(defaultValue="20") @Min(1) @Max(100) int size) {
        return service.inbox(jwt, unread, page, size);
    }

    @PutMapping("/{id}/read")
    public Notice read(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id) {
        return service.read(jwt, id);
    }
}
