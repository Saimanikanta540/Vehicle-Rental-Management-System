package com.wtn.vehicle.service;

import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.backoff.BackOff;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class VehicleReturnConsumer {
    static final String GROUP = "vehicle-service-returns-v1";
    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    public VehicleReturnConsumer(JdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional
    @KafkaListener(topics="booking-events", groupId=GROUP)
    public void receive(ConsumerRecord<String,String> record) {
        ReturnEvent event;
        try {
            JsonNode root = json.readTree(record.value());
            String type = root.path("eventType").stringValue();
            if (Set.of("BookingCreated","BookingConfirmed","BookingCancelled","BookingExpired").contains(type)) return;
            if (!"VehicleReturned".equals(type) || !"booking-service".equals(root.path("producer").stringValue())
                    || !"1".equals(root.path("schemaVersion").toString())
                    || !root.path("aggregateVersion").isIntegralNumber()
                    || root.path("aggregateVersion").longValue() < 1) throw new IllegalArgumentException();
            UUID id = UUID.fromString(root.path("eventId").stringValue());
            UUID.fromString(root.path("correlationId").stringValue());
            Instant.parse(root.path("occurredAt").stringValue());
            JsonNode data = root.path("data");
            long booking = positive(data,"bookingId");
            positive(data,"customerId");
            if (!Long.toString(booking).equals(record.key()) || booking != positive(root,"aggregateId")) {
                throw new IllegalArgumentException();
            }
            event = new ReturnEvent(id, booking, positive(data,"vehicleId"),
                LocalDateTime.ofInstant(Instant.parse(data.path("returnedAt").stringValue()),ZoneOffset.UTC));
        } catch (RuntimeException invalid) {
            throw new IllegalArgumentException("Invalid vehicle return event");
        }

        if (jdbc.update("INSERT IGNORE INTO inbox(consumer,event_id,processed_at) VALUES (?,?,UTC_TIMESTAMP(6))",
                GROUP, event.id().toString()) == 0) return;
        // Older returns cannot replace newer evidence. Never change fleet status here.
        jdbc.update("""
            INSERT INTO last_returns(vehicle_id,booking_id,returned_at) VALUES (?,?,?)
            ON DUPLICATE KEY UPDATE booking_id=IF(returned_at < ?, ?, booking_id),
                returned_at=GREATEST(returned_at,?)
            """, event.vehicle(), event.booking(), event.time(), event.time(), event.booking(), event.time());
    }

    private record ReturnEvent(UUID id, long booking, long vehicle, LocalDateTime time) {}

    private static long positive(JsonNode data, String field) {
        String value = data.path(field).stringValue();
        long id = Long.parseLong(value);
        if (id <= 0 || !Long.toString(id).equals(value)) throw new IllegalArgumentException();
        return id;
    }

    private static void send(KafkaTemplate<String,String> template, String topic, String key, String body) {
        try {
            template.send(topic, key, body).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted publication");
        } catch (Exception ex) {
            throw new IllegalStateException("Unacknowledged publication");
        }
    }

    @Bean
    static DefaultErrorHandler failures(KafkaTemplate<String,String> kafka, JsonMapper json) {
        BackOff delays = () -> {
            var steps = List.of(1000L, 5000L, 30000L).iterator();
            return () -> steps.hasNext() ? steps.next() : -1L;
        };
        var handler = new DefaultErrorHandler((record, error) -> {
            String id = "unknown";
            try {
                id = UUID.fromString(json.readTree((String) record.value()).path("eventId").stringValue()).toString();
            } catch (RuntimeException malformed) {
                // Do not copy untrusted payloads or exception messages to the dead letter.
            }
            send(kafka, record.topic() + ".DLT", id, json.writeValueAsString(Map.of(
                "eventId", id, "topic", record.topic(), "partition", record.partition(),
                "offset", record.offset(), "error", "PROCESSING_FAILED")));
        }, delays);
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        return handler;
    }
}
