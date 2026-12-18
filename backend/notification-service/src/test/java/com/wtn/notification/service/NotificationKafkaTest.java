package com.wtn.notification.service;

import com.wtn.notification.repository.NotificationRepository;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.kafka.core.*;
import org.springframework.kafka.listener.*;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static com.wtn.notification.service.NotificationConsumerTest.envelope;

@EnabledIfSystemProperty(named="test.kafka", matches="true")
class NotificationKafkaTest {
    private static final String TOPIC = "test-phase53-events";
    private static final String DLT = TOPIC + ".notification.DLT";
    private final Map<String,Object> settings = Map.of("bootstrap.servers","localhost:9092",
        "enable.auto.commit",false,"auto.offset.reset","earliest","allow.auto.create.topics",false);

    @Test void restartProcessesOfflineRecordsAndQuarantinesInvalidInput() throws Exception {
        var repository = mock(NotificationRepository.class);
        var json = JsonMapper.builder().build();
        var listener = new NotificationConsumer(repository,json);
        var producer = new DefaultKafkaProducerFactory<String,String>(Map.of("bootstrap.servers","localhost:9092",
            "acks","all"), new StringSerializer(),new StringSerializer());
        var kafka = new KafkaTemplate<>(producer);
        var properties = new ContainerProperties(TOPIC);
        properties.setGroupId("test-phase53-" + UUID.randomUUID());
        properties.setAckMode(ContainerProperties.AckMode.RECORD);
        UUID first = UUID.randomUUID(), bad = UUID.randomUUID(), offline = UUID.randomUUID();
        UUID returned = UUID.randomUUID();
        properties.setMessageListener((MessageListener<String,String>) record -> {
            // Ignore records retained from other test runs.
            if (record.value().contains(first.toString()) || record.value().contains(bad.toString())
                    || record.value().contains(offline.toString()) || record.value().contains(returned.toString())) listener.booking(record);
        });
        var container = new KafkaMessageListenerContainer<>(new DefaultKafkaConsumerFactory<>(settings,
            new StringDeserializer(),new StringDeserializer()),properties);
        container.setCommonErrorHandler(NotificationConsumer.failures(kafka,json));
        try {
            container.start();
            send(kafka,envelope("BookingCreated",first,7));
            verify(repository,timeout(25000)).deliver(eq(7L),eq(42L),eq("BookingCreated"),anyString(),
                eq(first.toString()),any());
            container.stop();

            send(kafka,envelope("BookingCreated",bad,7).replace("BookingCreated","UnknownEvent"));
            var retained = envelope("BookingCancelled",offline,7);
            send(kafka,retained);
            send(kafka,retained);
            send(kafka,envelope("VehicleReturned",returned,7));
            container.start();
            verify(repository,timeout(30000).times(2)).deliver(eq(7L),eq(42L),eq("BookingCancelled"),
                anyString(),eq(offline.toString()),any());
            verify(repository,timeout(10000)).deliver(eq(7L),eq(42L),eq("VehicleReturned"),
                eq("Vehicle return recorded for booking 42."),eq(returned.toString()),any());
            verify(repository,never()).deliver(anyLong(),anyLong(),anyString(),anyString(),eq(bad.toString()),any());
            try (var reader = new KafkaConsumer<String,String>(settings,new StringDeserializer(),new StringDeserializer())) {
                var partitions = reader.partitionsFor(DLT).stream().map(p -> new TopicPartition(DLT,p.partition())).toList();
                reader.assign(partitions);
                reader.seekToBeginning(partitions);
                var deadline = Instant.now().plusSeconds(15);
                while (Instant.now().isBefore(deadline)) {
                    for (var record : reader.poll(Duration.ofMillis(500))) {
                        if (bad.toString().equals(record.key())) {
                            var diagnostic = json.readTree(record.value());
                            assertEquals(TOPIC,diagnostic.path("topic").stringValue());
                            assertTrue(diagnostic.has("offset") && diagnostic.has("partition"));
                            assertFalse(diagnostic.has("data") || record.value().contains("customerId"));
                            return;
                        }
                    }
                }
                fail("Expected an acknowledged isolated dead letter");
            }
        } finally {
            container.stop();
            producer.destroy();
        }
    }

    private void send(KafkaTemplate<String,String> kafka,String body) throws Exception {
        kafka.send(TOPIC,"42",body).get(15,TimeUnit.SECONDS);
    }
}
