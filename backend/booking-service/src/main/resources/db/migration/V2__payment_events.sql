ALTER TABLE bookings ADD payment_id BIGINT UNIQUE;

CREATE TABLE booking_payments (
    payment_id BIGINT PRIMARY KEY,
    booking_id BIGINT NOT NULL,
    outcome VARCHAR(16) NOT NULL,
    refund_status VARCHAR(16),
    event_version BIGINT NOT NULL,
    FOREIGN KEY (booking_id) REFERENCES bookings(booking_id)
);

CREATE TABLE outbox (
    event_id CHAR(36) PRIMARY KEY,
    sequence_no BIGINT AUTO_INCREMENT UNIQUE,
    topic VARCHAR(60) NOT NULL,
    partition_key VARCHAR(20) NOT NULL,
    envelope JSON NOT NULL,
    created_at DATETIME(6) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(6) NOT NULL,
    published_at DATETIME(6),
    INDEX due_events (published_at,next_attempt_at),
    INDEX event_order (topic,partition_key,published_at,sequence_no)
);

CREATE TABLE inbox (
    consumer VARCHAR(60) NOT NULL,
    event_id CHAR(36) NOT NULL,
    processed_at DATETIME(6) NOT NULL,
    PRIMARY KEY (consumer,event_id)
);
