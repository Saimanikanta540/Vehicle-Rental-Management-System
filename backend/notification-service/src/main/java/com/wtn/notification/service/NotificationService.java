package com.wtn.notification.service;

import com.wtn.notification.dto.NotificationDtos.*;
import com.wtn.notification.exception.ApiFailure;
import com.wtn.notification.repository.NotificationRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@PreAuthorize("isAuthenticated()")
public class NotificationService {
    private final NotificationRepository notifications;

    public NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    public Results inbox(Jwt jwt, Boolean unread, int page, int size) {
        var rows = notifications.inbox(Long.parseLong(jwt.getSubject()), unread, PageRequest.of(page, size));
        return new Results(rows.map(n -> n.view()).getContent(), page, size, rows.getTotalElements());
    }

    @Transactional
    public Notice read(Jwt jwt, long id) {
        long userId = Long.parseLong(jwt.getSubject());
        notifications.markRead(id, userId);
        return notifications.findByNotificationIdAndUserId(id, userId)
            .orElseThrow(() -> new ApiFailure(404, "NOT_FOUND", "Notification not found")).view();
    }
}
