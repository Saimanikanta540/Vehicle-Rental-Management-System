CREATE TABLE vehicle_gates (
    vehicle_id BIGINT PRIMARY KEY,
    fleet_version BIGINT NOT NULL,
    freeze_token CHAR(36) UNIQUE,
    blocked BOOLEAN NOT NULL DEFAULT FALSE
) ENGINE=InnoDB;

CREATE TABLE gate_operations (
    operation_id CHAR(36) PRIMARY KEY,
    vehicle_id BIGINT NOT NULL,
    expected_version BIGINT NOT NULL,
    resulting_version BIGINT,
    state VARCHAR(20) NOT NULL,
    blocked BOOLEAN NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    FOREIGN KEY (vehicle_id) REFERENCES vehicle_gates(vehicle_id),
    INDEX fleet_history (vehicle_id, updated_at),
    INDEX recovery (state, updated_at)
) ENGINE=InnoDB;

CREATE TABLE bookings (
    booking_id BIGINT PRIMARY KEY AUTO_INCREMENT,
    customer_id BIGINT NOT NULL,
    vehicle_id BIGINT NOT NULL,
    pickup_date DATE NOT NULL,
    return_date DATE NOT NULL,
    days INT NOT NULL,
    daily_rate DECIMAL(10,2) NOT NULL,
    total_amount DECIMAL(10,2) NOT NULL,
    currency CHAR(3) NOT NULL,
    booking_status VARCHAR(30) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    reason VARCHAR(80),
    cancelled_at DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    version BIGINT NOT NULL,
    FOREIGN KEY (vehicle_id) REFERENCES vehicle_gates(vehicle_id),
    CHECK (days > 0 AND days = DATEDIFF(return_date, pickup_date)),
    CHECK (currency = 'INR' AND daily_rate > 0 AND total_amount = days * daily_rate),
    CHECK (booking_status IN ('PENDING_PAYMENT','CONFIRMED','CANCELLED','EXPIRED','PICKED_UP','RETURNED')),
    INDEX allocations (vehicle_id, booking_status, pickup_date, return_date),
    INDEX customer_history (customer_id, created_at, booking_id),
    INDEX due_holds (booking_status, expires_at),
    INDEX pickup_schedule (pickup_date, booking_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE request_keys (
    actor BIGINT NOT NULL,
    operation VARCHAR(64) NOT NULL,
    request_key CHAR(36) NOT NULL,
    body_digest CHAR(64) NOT NULL,
    resource_id BIGINT,
    result_status SMALLINT,
    response_body JSON,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (actor, operation, request_key),
    FOREIGN KEY (resource_id) REFERENCES bookings(booking_id)
) ENGINE=InnoDB;
