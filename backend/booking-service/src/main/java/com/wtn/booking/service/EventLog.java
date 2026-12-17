package com.wtn.booking.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class EventLog {
    static final String GROUP = "booking-service-payments-v1";
    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    public EventLog(JdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public record Event(UUID eventId, String eventType, int schemaVersion, Instant occurredAt,
                        String producer, UUID correlationId, String aggregateId, long aggregateVersion,
                        Map<String,String> data) {}

    void append(String type, String topic, String key, UUID correlation, String aggregate,
                long version, Map<String,String> data) {
        var event = new Event(UUID.randomUUID(), type, 1, Instant.now(), "booking-service",
            correlation, aggregate, version, data);
        jdbc.update("""
            INSERT INTO outbox(event_id,topic,partition_key,envelope,created_at,next_attempt_at)
            VALUES (?,?,?,?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))
            """, event.eventId().toString(), topic, key, json.writeValueAsString(event));
    }

    boolean first(Event event) {
        return jdbc.update("INSERT IGNORE INTO inbox(consumer,event_id,processed_at) VALUES (?,?,UTC_TIMESTAMP(6))",
            GROUP, event.eventId().toString()) == 1;
    }

    static void require(boolean valid) {
        if (!valid) throw new IllegalArgumentException("Invalid event");
    }

    Event parse(ConsumerRecord<String,String> record) {
        try {
            var root = json.readTree(record.value());
            require(root.path("schemaVersion").isIntegralNumber() && root.path("aggregateVersion").isIntegralNumber());
            var event = json.treeToValue(root, Event.class);
            require(event.schemaVersion() == 1 && event.eventId() != null && event.correlationId() != null
                && event.occurredAt() != null && event.aggregateVersion() > 0
                && "payment-service".equals(event.producer()));
            var data = event.data();
            for (String id : List.of("bookingId", "customerId", "paymentId")) {
                long value = Long.parseLong(data.get(id));
                require(value > 0 && Long.toString(value).equals(root.path("data").path(id).stringValue()));
            }
            require(data.get("bookingId").equals(record.key())
                && data.get("paymentId").equals(root.path("aggregateId").stringValue())
                && "INR".equals(data.get("currency"))
                && root.path("data").path("amount").stringValue().matches("(0|[1-9][0-9]{0,7})[.][0-9]{2}")
                && new BigDecimal(data.get("amount")).signum() > 0);
            switch (event.eventType()) {
                case "PaymentSuccessful" -> require(event.aggregateVersion() == 1);
                case "PaymentFailed" -> require(event.aggregateVersion() == 1 && !data.get("reasonCode").isBlank());
                case "PaymentRefunded" -> {
                    require(event.aggregateVersion() > 1);
                    Instant.parse(data.get("refundedAt"));
                }
                default -> throw new IllegalArgumentException();
            }
            return event;
        } catch (RuntimeException malformed) {
            throw new IllegalArgumentException("Invalid event");
        }
    }
}
