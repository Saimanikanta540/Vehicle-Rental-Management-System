package com.wtn.booking.service;

import com.wtn.booking.dto.BookingDtos.*;
import com.wtn.booking.entity.Booking.Status;
import java.time.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.*;
import org.springframework.kafka.core.*;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VehicleReturnedRelayTest {
    @Test @EnabledIfSystemProperty(named="test.kafka", matches="true")
    void failedSendThenRestartPublishesOriginalReturnToIsolatedTopic() {
        var jdbc = mock(JdbcTemplate.class);
        var tx = mock(TransactionTemplate.class);
        var json = JsonMapper.builder().build();
        var events = new BookingEvents(new EventLog(jdbc,json),jdbc,null,null,tx);
        var key = UUID.randomUUID();
        Instant now = Instant.now();
        var handover = new Handover("23",now.minusSeconds(60),"Private","24",now,"Private");
        LocalDate day = LocalDate.now();
        events.returned(new View("42","7","3",day,day.plusDays(1),1,"100.00","INR","100.00",
            Status.RETURNED,now.minusSeconds(120),"91",3,handover,null),key);
        var captured = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(contains("INTO outbox"),anyString(),eq("booking-events"),eq("42"),captured.capture());
        String body = captured.getValue();
        var event = json.readValue(body,EventLog.Event.class);
        assertEquals("VehicleReturned",event.eventType());
        assertEquals(key,event.correlationId());
        assertEquals("42",event.aggregateId());
        assertEquals(3,event.aggregateVersion());
        assertEquals(Map.of("bookingId","42","vehicleId","3","customerId","7","returnedAt",now.toString()),event.data());

        String topic = "test-phase53-events";
        String id = event.eventId().toString();
        var row = new EventRelay.Pending(id,topic,"42",body);
        when(jdbc.query(anyString(),org.mockito.ArgumentMatchers.<RowMapper<EventRelay.Pending>>any()))
            .thenReturn(List.of(row));
        doAnswer(i -> {
            ((Consumer<?>) i.getArgument(0)).accept(null);
            return null;
        }).when(tx).executeWithoutResult(any());
        KafkaTemplate<String,String> unavailable = mock(KafkaTemplate.class);
        when(unavailable.send(topic,"42",body)).thenReturn(CompletableFuture.failedFuture(new RuntimeException()));
        new EventRelay(jdbc,tx,unavailable).publish();
        verify(jdbc).update(contains("next_attempt_at="),eq(id));
        verify(jdbc,never()).update(contains("published_at="),eq(id));

        var factory = new DefaultKafkaProducerFactory<String,String>(Map.of("bootstrap.servers","localhost:9092",
            "acks","all"),new StringSerializer(),new StringSerializer());
        try (var reader = new KafkaConsumer<String,String>(Map.of("bootstrap.servers","localhost:9092",
                "enable.auto.commit",false,"allow.auto.create.topics",false),new StringDeserializer(),new StringDeserializer())) {
            var partitions = reader.partitionsFor(topic).stream().map(p -> new TopicPartition(topic,p.partition())).toList();
            reader.assign(partitions);
            reader.endOffsets(partitions).forEach(reader::seek);
            new EventRelay(jdbc,tx,new KafkaTemplate<>(factory)).publish();
            verify(jdbc).update(contains("published_at="),eq(id));
            Instant deadline = Instant.now().plusSeconds(15);
            while (Instant.now().isBefore(deadline)) {
                for (var record : reader.poll(Duration.ofMillis(500))) {
                    if (body.equals(record.value())) {
                        assertEquals("42",record.key());
                        return;
                    }
                }
            }
            fail("Return was not received");
        } finally {
            factory.destroy();
        }
    }
}
