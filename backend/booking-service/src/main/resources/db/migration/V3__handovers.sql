CREATE TABLE handovers (
    booking_id BIGINT PRIMARY KEY,
    pickup_staff_id BIGINT NOT NULL,
    picked_up_at DATETIME(6) NOT NULL,
    pickup_notes VARCHAR(500),
    return_staff_id BIGINT,
    returned_at DATETIME(6),
    return_notes VARCHAR(500),
    FOREIGN KEY (booking_id) REFERENCES bookings(booking_id),
    CHECK ((returned_at IS NULL AND return_staff_id IS NULL AND return_notes IS NULL)
        OR (returned_at IS NOT NULL AND return_staff_id IS NOT NULL AND returned_at >= picked_up_at)),
    INDEX return_history (returned_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
