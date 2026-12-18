package com.wtn.notification.service;

import com.wtn.notification.repository.NotificationRepository;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.stereotype.Component;
import org.springframework.util.backoff.BackOff;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class NotificationConsumer {
    private final NotificationRepository notifications;
    private final JsonMapper json;

    public NotificationConsumer(NotificationRepository notifications, JsonMapper json) {
        this.notifications = notifications;
        this.json = json;
    }

    @KafkaListener(topics="booking-events", groupId="notification-service-bookings-v1")
    public void booking(ConsumerRecord<String,String> record) {
        receive(record, "booking-service");
    }

    @KafkaListener(topics="payment-events", groupId="notification-service-payments-v1")
    public void payment(ConsumerRecord<String,String> record) {
        receive(record, "payment-service");
    }

    private void receive(ConsumerRecord<String,String> record, String producer) {
        Delivery notice;
        try {
            notice = validate(json.readTree(record.value()), record.key(), producer);
        } catch (RuntimeException invalid) {
            throw new IllegalArgumentException("Invalid notification event");
        }
        // Repository transaction commits before the listener returns and Kafka advances the offset.
        notifications.deliver(notice.user(), notice.booking(), notice.type(), notice.message(),
            notice.eventId().toString(), notice.createdAt());
    }

    private record Delivery(UUID eventId, long user, long booking, String type, String message,
                            LocalDateTime createdAt) {}

    private Delivery validate(JsonNode root, String key, String producer) {
        require(root.path("schemaVersion").isIntegralNumber() && "1".equals(root.path("schemaVersion").asString()));
        require(producer.equals(text(root,"producer")));
        UUID eventId = uuid(root,"eventId");
        uuid(root,"correlationId");
        Instant occurred = Instant.parse(text(root,"occurredAt"));
        LocalDateTime created = LocalDateTime.ofInstant(occurred,ZoneOffset.UTC);
        require(created.getYear() >= 1000 && created.getYear() <= 9999);
        String type = text(root,"eventType");
        JsonNode version = root.path("aggregateVersion");
        require(version.isIntegralNumber() && version.canConvertToLong() && version.longValue() >= 0);
        JsonNode data = root.path("data");
        long user = id(data,"customerId");
        long booking = id(data,"bookingId");
        require(Long.toString(booking).equals(key));
        long aggregate = id(root,"aggregateId");
        String message;
        if ("booking-service".equals(producer)) {
            require(aggregate == booking);
            id(data,"vehicleId");
            require(type.equals("BookingCreated") ? version.longValue() == 0 : version.longValue() > 0);
            message = bookingMessage(type, data, booking);
        } else {
            require(aggregate == id(data,"paymentId"));
            require(version.longValue() == (type.equals("PaymentRefunded") ? 2 : 1));
            message = paymentMessage(type, data, booking);
        }
        return new Delivery(eventId, user, booking, type, message, created);
    }

    private String bookingMessage(String type, JsonNode data, long booking) {
        String subject = "Booking " + booking;
        return switch (type) {
            case "BookingCreated" -> {
                dates(data);
                var expiry = Instant.parse(text(data,"expiresAt"));
                yield subject + " was created. Payment of " + money(data,"totalAmount") + " due by " + expiry + ".";
            }
            case "BookingConfirmed" -> {
                id(data,"paymentId");
                dates(data);
                yield subject + " is confirmed for " + text(data,"pickupDate") + " to " + text(data,"returnDate") + ".";
            }
            case "BookingCancelled" -> {
                text(data,"reasonCode");
                yield subject + " was cancelled.";
            }
            case "BookingExpired" -> {
                Instant.parse(text(data,"expiresAt"));
                yield subject + " expired before confirmation.";
            }
            case "VehicleReturned" -> {
                Instant.parse(text(data,"returnedAt"));
                yield "Vehicle return recorded for booking " + booking + ".";
            }
            default -> throw new IllegalArgumentException();
        };
    }

    private String paymentMessage(String type, JsonNode data, long booking) {
        String amount = money(data,"amount");
        return switch (type) {
            case "PaymentSuccessful" -> "Payment of " + amount + " received for booking " + booking + ".";
            case "PaymentFailed" -> {
                text(data,"reasonCode");
                yield "Payment of " + amount + " failed for booking " + booking + ".";
            }
            case "PaymentRefunded" -> {
                Instant.parse(text(data,"refundedAt"));
                yield "Refund of " + amount + " issued for booking " + booking + ".";
            }
            default -> throw new IllegalArgumentException();
        };
    }

    private static String text(JsonNode node, String field) {
        String value = node.path(field).stringValue();
        require(value != null && !value.isBlank());
        return value;
    }

    private static UUID uuid(JsonNode node, String field) {
        String value = text(node,field);
        UUID uuid = UUID.fromString(value);
        require(uuid.toString().equalsIgnoreCase(value));
        return uuid;
    }

    private static long id(JsonNode node, String field) {
        String value = text(node,field);
        long id = Long.parseLong(value);
        require(id > 0 && Long.toString(id).equals(value));
        return id;
    }

    private static void dates(JsonNode data) {
        require(LocalDate.parse(text(data,"pickupDate")).isBefore(LocalDate.parse(text(data,"returnDate"))));
    }

    private static String money(JsonNode data, String field) {
        String value = text(data,field);
        require("INR".equals(text(data,"currency")) && value.matches("(0|[1-9][0-9]{0,7})[.][0-9]{2}")
            && new BigDecimal(value).signum() > 0);
        return "INR " + value;
    }

    private static void require(boolean valid) {
        if (!valid) throw new IllegalArgumentException();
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
                id = uuid(json.readTree((String) record.value()),"eventId").toString();
            } catch (RuntimeException malformed) {
                // Never forward the original payload or exception text.
            }
            var diagnostic = Map.of("eventId", id, "topic", record.topic(), "partition", record.partition(),
                "offset", record.offset(), "error", "NOTIFICATION_FAILED");
            try {
                kafka.send(record.topic() + ".notification.DLT", id, json.writeValueAsString(diagnostic))
                    .get(10, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted dead-letter publication");
            } catch (Exception unavailable) {
                throw new IllegalStateException("Dead letter not acknowledged");
            }
        }, delays);
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        return handler;
    }
}
