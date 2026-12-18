package com.wtn.notification.service;

import com.wtn.notification.repository.NotificationRepository;
import java.time.*;
import java.util.*;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.TransientDataAccessResourceException;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationConsumerTest {
    final JsonMapper json = JsonMapper.builder().build();
    final NotificationRepository repository = mock(NotificationRepository.class);
    final NotificationConsumer consumer = new NotificationConsumer(repository,json);
    static final String TIME = "2026-12-17T10:30:00.123456Z";

    static String envelope(String type, UUID id, long user) {
        boolean payment = type.startsWith("Payment");
        Map<String,String> data = new HashMap<>();
        data.put("bookingId","42");
        data.put("customerId",Long.toString(user));
        if (!payment) data.put("vehicleId","3");
        if (payment || type.equals("BookingConfirmed")) data.put("paymentId","91");
        if (payment || type.equals("BookingCreated")) {
            data.put(payment ? "amount" : "totalAmount","7500.00");
            data.put("currency","INR");
        }
        if (type.equals("BookingCreated") || type.equals("BookingConfirmed")) {
            data.put("pickupDate","2027-01-01");
            data.put("returnDate","2027-01-04");
        }
        if (type.equals("BookingCreated") || type.equals("BookingExpired")) data.put("expiresAt","2026-12-17T10:45:00Z");
        if (type.equals("BookingCancelled") || type.equals("PaymentFailed")) data.put("reasonCode","DECLINED");
        if (type.equals("PaymentRefunded")) data.put("refundedAt",TIME);
        if (type.equals("VehicleReturned")) data.put("returnedAt",TIME);
        return JsonMapper.builder().build().writeValueAsString(Map.of(
            "eventId",id.toString(), "eventType",type, "schemaVersion",1, "occurredAt",TIME,
            "correlationId",UUID.randomUUID().toString(), "producer",payment ? "payment-service" : "booking-service",
            "aggregateId",payment ? "91" : "42",
            "aggregateVersion",type.equals("BookingCreated") ? 0 : type.equals("PaymentRefunded") ? 2 : 1,
            "data",data));
    }

    @ParameterizedTest
    @CsvSource({
        "BookingCreated,Booking 42 was created. Payment of INR 7500.00 due by 2026-12-17T10:45:00Z.",
        "BookingConfirmed,Booking 42 is confirmed for 2027-01-01 to 2027-01-04.",
        "BookingCancelled,Booking 42 was cancelled.",
        "BookingExpired,Booking 42 expired before confirmation.",
        "VehicleReturned,Vehicle return recorded for booking 42.",
        "PaymentSuccessful,Payment of INR 7500.00 received for booking 42.",
        "PaymentFailed,Payment of INR 7500.00 failed for booking 42.",
        "PaymentRefunded,Refund of INR 7500.00 issued for booking 42."
    })
    void mapsOnlyTheReportedFact(String type, String message) {
        UUID id = UUID.randomUUID();
        var record = new ConsumerRecord<>("test-phase53-events",0,0,"42",envelope(type,id,7));
        if (type.startsWith("Payment")) consumer.payment(record);
        else consumer.booking(record);
        verify(repository).deliver(7,42,type,message,id.toString(),LocalDateTime.ofInstant(Instant.parse(TIME),ZoneOffset.UTC));
    }

    @Test void rejectsMalformedUnsupportedAndMisdirectedRecords() {
        String valid = envelope("PaymentSuccessful",UUID.randomUUID(),7);
        for (String bad : List.of("{}", "bad", valid.replace("PaymentSuccessful","Other"),
                valid.replace("payment-service","booking-service"), valid.replace("\"schemaVersion\":1","\"schemaVersion\":2"),
                valid.replace("aggregateVersion","version"), valid.replace("correlationId","missing"),
                valid.replace("eventId","missing"),valid.replace("customerId","missing"),valid.replace(TIME,"bad"),
                valid.replace("aggregateId","missing"),valid.replace("7500.00","-5.00"),valid.replace("INR","USD"),
                valid.replace("\"7\"","7"),valid.replace("paymentId","missing"))) {
            assertThrows(IllegalArgumentException.class, () ->
                consumer.payment(new ConsumerRecord<>("test-phase53-events",0,0,"42",bad)));
        }
        assertThrows(IllegalArgumentException.class, () ->
            consumer.payment(new ConsumerRecord<>("test-phase53-events",0,0,"91",valid)));
        assertThrows(IllegalArgumentException.class, () ->
            consumer.booking(new ConsumerRecord<>("test-phase53-events",0,0,"42",valid)));
        verifyNoInteractions(repository);
    }

    @Test void temporaryStorageFailureEscapesForRetry() {
        doThrow(new TransientDataAccessResourceException("retry")).doNothing()
            .when(repository).deliver(anyLong(),anyLong(),anyString(),anyString(),anyString(),any());
        var record = new ConsumerRecord<>("test-phase53-events",0,0,"42",envelope("BookingCancelled",UUID.randomUUID(),7));
        assertThrows(TransientDataAccessResourceException.class,() -> consumer.booking(record));
        consumer.booking(record);
        verify(repository,times(2)).deliver(anyLong(),anyLong(),anyString(),anyString(),anyString(),any());
    }
}
