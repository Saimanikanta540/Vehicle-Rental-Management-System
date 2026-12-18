package com.wtn.notification.dto;

import java.time.Instant;
import java.util.List;

public final class NotificationDtos {
    private NotificationDtos() {}

    public record Notice(String notificationId, String bookingId, String notificationType,
                         String message, Instant createdAt, Instant readAt) {}

    public record Results(List<Notice> items, int page, int size, long total) {}
}
