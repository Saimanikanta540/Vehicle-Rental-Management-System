CREATE TABLE payments (
    payment_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_id BIGINT NOT NULL UNIQUE,
    customer_id BIGINT NOT NULL,
    amount DECIMAL(10,2) NOT NULL,
    currency CHAR(3) NOT NULL,
    payment_method VARCHAR(30) NOT NULL,
    payment_status VARCHAR(30) NOT NULL,
    provider_ref VARCHAR(100) UNIQUE,
    failure_code VARCHAR(40),
    transaction_date DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    version BIGINT NOT NULL,
    correlation_id CHAR(36) NOT NULL,
    checked_at DATETIME(6),
    CHECK (amount > 0 AND currency='INR' AND payment_method='SIMULATED'),
    CHECK (payment_status IN ('PROCESSING','SUCCESSFUL','FAILED')),
    INDEX (customer_id,transaction_date),
    INDEX (payment_status,updated_at)
);

CREATE TABLE invoices (
    invoice_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    payment_id BIGINT NOT NULL UNIQUE,
    invoice_number VARCHAR(40) NOT NULL UNIQUE,
    issued_at DATETIME(6) NOT NULL,
    amount DECIMAL(10,2) NOT NULL,
    currency CHAR(3) NOT NULL,
    FOREIGN KEY (payment_id) REFERENCES payments(payment_id)
);

CREATE TABLE reversals (
    payment_id BIGINT PRIMARY KEY,
    state VARCHAR(30) NOT NULL,
    refund_ref VARCHAR(100) NOT NULL UNIQUE,
    updated_at DATETIME(6) NOT NULL,
    FOREIGN KEY (payment_id) REFERENCES payments(payment_id),
    INDEX (state,updated_at)
);

CREATE TABLE request_keys (
    actor BIGINT NOT NULL,
    operation VARCHAR(20) NOT NULL,
    request_key CHAR(36) NOT NULL,
    body_digest CHAR(64) NOT NULL,
    resource_id BIGINT,
    result_status INT,
    response_body JSON,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (actor,operation,request_key),
    FOREIGN KEY (resource_id) REFERENCES payments(payment_id)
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
