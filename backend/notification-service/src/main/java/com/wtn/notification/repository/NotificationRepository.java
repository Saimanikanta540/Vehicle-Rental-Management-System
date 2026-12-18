package com.wtn.notification.repository;

import com.wtn.notification.entity.Notification;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.transaction.annotation.Transactional;

public interface NotificationRepository extends JpaRepository<Notification,Long> {
    // A replay leaves the original message and read timestamp intact.
    @Transactional
    @Modifying
    @Query(value="""
        INSERT INTO notifications(user_id, booking_id, notification_type, message, event_id, created_at)
        VALUES (:userId, :bookingId, :type, :message, :eventId, :createdAt)
        ON DUPLICATE KEY UPDATE event_id=event_id
        """, nativeQuery=true)
    void deliver(long userId, long bookingId, String type, String message, String eventId, LocalDateTime createdAt);

    @Query("""
        select n from Notification n where n.userId=:userId and
          (:unread is null or (:unread=true and n.readAt is null) or (:unread=false and n.readAt is not null))
        order by n.createdAt desc, n.notificationId desc
        """)
    Page<Notification> inbox(long userId, Boolean unread, Pageable pageable);

    @Modifying(clearAutomatically=true)
    @Query(value="""
        UPDATE notifications SET read_at=UTC_TIMESTAMP(6)
        WHERE notification_id=:id AND user_id=:userId AND read_at IS NULL
        """, nativeQuery=true)
    void markRead(long id, long userId);

    Optional<Notification> findByNotificationIdAndUserId(long id, long userId);
}
