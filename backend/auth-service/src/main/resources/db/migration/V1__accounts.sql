CREATE TABLE accounts (
    user_id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(100) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL,
    registration_key VARCHAR(36) NOT NULL,
    pending_name VARCHAR(100) NOT NULL,
    pending_phone VARCHAR(15) NOT NULL,
    CONSTRAINT uq_account_email UNIQUE (email),
    CONSTRAINT uq_registration_key UNIQUE (registration_key),
    CONSTRAINT valid_role CHECK (role IN ('ADMIN', 'CUSTOMER', 'STAFF')),
    INDEX account_access (role, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;
