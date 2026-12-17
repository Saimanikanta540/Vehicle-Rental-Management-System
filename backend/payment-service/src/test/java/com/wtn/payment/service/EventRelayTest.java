package com.wtn.payment.service;

import java.time.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.*;
import org.springframework.kafka.core.*;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EventRelayTest {
    static final String TOPIC = "test-phase52-events";
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    final TransactionTemplate tx = mock(TransactionTemplate.class);
    final UUID id = UUID.randomUUID();
    final String key = "42";
    final JsonMapper json = JsonMapper.builder().build();
    final String body = json.writeValueAsString(new EventLog.Event(id,"PaymentSuccessful",1,Instant.now(),
        "payment-service",UUID.randomUUID(),"91",1,Map.of("bookingId",key,"customerId","7","paymentId","91",
        "currency","INR","amount","7500.00")));

    @BeforeEach void setup() {
        doAnswer(i -> {
            ((Consumer<?>) i.getArgument(0)).accept(null);
            return null;
        }).when(tx).executeWithoutResult(any());
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<EventRelay.Pending>>any()))
            .thenReturn(List.of(new EventRelay.Pending(id.toString(), TOPIC, key, body)));
    }

    @Test void unacknowledgedSendRetainsOriginalEventForRetry() {
        KafkaTemplate<String,String> kafka = mock(KafkaTemplate.class);
        when(kafka.send(TOPIC, key, body)).thenReturn(CompletableFuture.failedFuture(new RuntimeException()),
            CompletableFuture.completedFuture(null));
        new EventRelay(jdbc,tx,kafka).publish();
        verify(jdbc).update(contains("next_attempt_at="), eq(id.toString()));
        verify(jdbc, never()).update(contains("published_at="), eq(id.toString()));
        new EventRelay(jdbc,tx,kafka).publish();
        verify(kafka,times(2)).send(TOPIC,key,body);
        verify(jdbc).update(contains("published_at="), eq(id.toString()));
    }

    @Test @EnabledIfSystemProperty(named="test.kafka", matches="true")
    void realBrokerPublicationAndReplayAfterConsumerRestart() {
        var factory = new DefaultKafkaProducerFactory<String,String>(Map.of("bootstrap.servers","localhost:9092",
            "acks","all","enable.idempotence",true), new StringSerializer(), new StringSerializer());
        try {
            var relay = new EventRelay(jdbc,tx,new KafkaTemplate<>(factory));
            relay.publish();
            verify(jdbc).update(contains("published_at="), eq(id.toString()));
            var partitions = List.of(new TopicPartition(TOPIC,0),new TopicPartition(TOPIC,1),new TopicPartition(TOPIC,2));
            for (int pass=0; pass<2; pass++) {
                try (var consumer = new KafkaConsumer<String,String>(Map.of("bootstrap.servers","localhost:9092",
                        "enable.auto.commit",false,"allow.auto.create.topics",false),
                        new StringDeserializer(), new StringDeserializer())) {
                    consumer.assign(partitions);
                    consumer.seekToBeginning(partitions);
                    var deadline = Instant.now().plusSeconds(15);
                    boolean found = false;
                    while (!found && Instant.now().isBefore(deadline)) {
                        for (var record : consumer.poll(Duration.ofMillis(500))) {
                            if (body.equals(record.value())) {
                                assertEquals(key,record.key());
                                found = true;
                            }
                        }
                    }
                    assertTrue(found);
                }
            }
        } finally {
            factory.destroy();
        }
    }
}
