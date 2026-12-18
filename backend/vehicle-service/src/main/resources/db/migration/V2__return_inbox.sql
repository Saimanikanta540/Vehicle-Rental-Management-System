CREATE TABLE inbox (
    consumer VARCHAR(60) NOT NULL,
    event_id CHAR(36) NOT NULL,
    processed_at DATETIME(6) NOT NULL,
    PRIMARY KEY (consumer, event_id)
) ENGINE=InnoDB;
