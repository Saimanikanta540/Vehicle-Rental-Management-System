CREATE TABLE vehicles (
    vehicle_id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    vehicle_name VARCHAR(100) NOT NULL,
    vehicle_type VARCHAR(50) NOT NULL,
    registration_number VARCHAR(30) NOT NULL,
    price_per_day DECIMAL(10,2) NOT NULL,
    currency CHAR(3) NOT NULL DEFAULT 'INR',
    availability_status VARCHAR(30) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    retired_at DATETIME(6),
    CONSTRAINT uq_registration UNIQUE (registration_number),
    CONSTRAINT valid_rate CHECK (price_per_day > 0 AND currency = 'INR'),
    CONSTRAINT valid_status CHECK (availability_status IN ('AVAILABLE','MAINTENANCE','RETIRED')),
    CONSTRAINT retirement_time CHECK ((availability_status = 'RETIRED') = (retired_at IS NOT NULL)),
    INDEX fleet_search (availability_status, vehicle_type, price_per_day, vehicle_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE request_keys (
    actor VARCHAR(64) NOT NULL,
    operation VARCHAR(100) NOT NULL,
    request_key CHAR(36) NOT NULL,
    body_digest CHAR(64) NOT NULL,
    resource_id BIGINT NOT NULL,
    FOREIGN KEY (resource_id) REFERENCES vehicles(vehicle_id),
    result_status SMALLINT NOT NULL,
    response_body JSON NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (actor, operation, request_key)
) ENGINE=InnoDB;

CREATE TABLE fleet_changes (
    operation_id CHAR(36) PRIMARY KEY,
    vehicle_id BIGINT NOT NULL,
    expected_version BIGINT NOT NULL,
    resulting_version BIGINT,
    state VARCHAR(20) NOT NULL,
    payload JSON NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    FOREIGN KEY (vehicle_id) REFERENCES vehicles(vehicle_id),
    INDEX pending_changes (state, updated_at)
) ENGINE=InnoDB;

CREATE TABLE last_returns (
    vehicle_id BIGINT PRIMARY KEY,
    booking_id BIGINT NOT NULL,
    returned_at DATETIME(6) NOT NULL,
    FOREIGN KEY (vehicle_id) REFERENCES vehicles(vehicle_id)
) ENGINE=InnoDB;
