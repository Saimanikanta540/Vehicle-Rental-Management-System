package com.wtn.notification.entity;

import com.wtn.notification.dto.NotificationDtos.Notice;
import jakarta.persistence.*;
import java.time.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name="notifications")
public class Notification {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long notificationId;
    private long userId;
    private long bookingId;
    @Column(length=50)
    private String notificationType;
    @Column(length=500)
    private String message;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(length=36)
    private String eventId;
    private LocalDateTime createdAt;
    private LocalDateTime readAt;

    public Notice view() {
        return new Notice(notificationId.toString(), Long.toString(bookingId), notificationType,
            message, createdAt.toInstant(ZoneOffset.UTC), readAt == null ? null : readAt.toInstant(ZoneOffset.UTC));
    }
}
