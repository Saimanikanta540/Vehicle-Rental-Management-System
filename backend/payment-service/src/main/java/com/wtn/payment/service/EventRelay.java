package com.wtn.payment.service;

import java.util.*;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.backoff.BackOff;
import tools.jackson.databind.json.JsonMapper;

@Component
@ConditionalOnProperty(name="events.enabled", matchIfMissing=true)
public class EventRelay {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final KafkaTemplate<String,String> kafka;

    public EventRelay(JdbcTemplate jdbc, TransactionTemplate tx, KafkaTemplate<String,String> kafka) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.kafka = kafka;
    }

    record Pending(String id, String topic, String key, String body) {}

    @Scheduled(fixedDelay=1000)
    public void publish() {
        // Lock only one outbox head until acknowledgement. Never skip an earlier unsent key sibling.
        tx.executeWithoutResult(status -> {
            var rows = jdbc.query("""
                SELECT event_id,topic,partition_key,envelope FROM outbox o
                WHERE published_at IS NULL AND next_attempt_at <= UTC_TIMESTAMP(6)
                AND NOT EXISTS (SELECT 1 FROM outbox p WHERE p.topic=o.topic AND p.partition_key=o.partition_key
                  AND p.sequence_no < o.sequence_no AND p.published_at IS NULL)
                ORDER BY sequence_no LIMIT 1 FOR UPDATE SKIP LOCKED
                """, (rs,n) -> new Pending(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4)));
            if (rows.isEmpty()) return;
            var row = rows.getFirst();
            try {
                send(kafka, row.topic(), row.key(), row.body());
            } catch (IllegalStateException unavailable) {
                jdbc.update("""
                    UPDATE outbox SET attempts=attempts+1,next_attempt_at=UTC_TIMESTAMP(6)+INTERVAL 5 SECOND
                    WHERE event_id=?
                    """, row.id());
                return;
            }
            jdbc.update("UPDATE outbox SET published_at=UTC_TIMESTAMP(6),attempts=attempts+1 WHERE event_id=?", row.id());
        });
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
