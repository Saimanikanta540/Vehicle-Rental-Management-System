CREATE TABLE notifications (
    notification_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    booking_id BIGINT NOT NULL,
    notification_type VARCHAR(50) NOT NULL,
    message VARCHAR(500) NOT NULL,
    event_id CHAR(36) NOT NULL UNIQUE,
    created_at DATETIME(6) NOT NULL,
    read_at DATETIME(6),
    INDEX user_history (user_id, created_at, notification_id),
    INDEX user_unread (user_id, read_at, created_at, notification_id)
);
