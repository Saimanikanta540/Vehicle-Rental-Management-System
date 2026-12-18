package com.wtn.notification.service;

import com.wtn.notification.exception.ApiFailure;
import com.wtn.notification.repository.NotificationRepository;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static com.wtn.notification.service.NotificationConsumerTest.*;

@EnabledIfEnvironmentVariable(named="NOTIFICATION_TEST_DB",matches="notification_db_test")
@SpringBootTest(properties={"spring.kafka.listener.auto-startup=false","eureka.client.enabled=false",
    "spring.datasource.url=jdbc:mysql://localhost:3306/notification_db_test"})
class NotificationMySqlTest {
    @Autowired NotificationConsumer consumer;
    @Autowired NotificationService service;
    @Autowired NotificationRepository repository;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean JwtDecoder decoder;
    final long user = ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);
    final Jwt owner = jwt(user);

    Jwt jwt(long subject) {
        return Jwt.withTokenValue("test").header("alg","RS256").subject(Long.toString(subject))
            .claim("role","CUSTOMER").build();
    }

    void authenticate(Jwt principal) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(principal,List.of()));
    }

    @BeforeEach void setup() { authenticate(owner); }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    ConsumerRecord<String,String> booking() {
        return new ConsumerRecord<>("test-phase53-events",0,0,"42",envelope("BookingCreated",UUID.randomUUID(),user));
    }

    @Test void concurrentReplayInsertsOnce() throws Exception {
        var event = booking();
        var barrier = new CyclicBarrier(2);
        Callable<Void> deliver = () -> {
            barrier.await(10,TimeUnit.SECONDS);
            consumer.booking(event);
            return null;
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(deliver);
            var second = pool.submit(deliver);
            first.get(20,TimeUnit.SECONDS);
            second.get(20,TimeUnit.SECONDS);
        }
        consumer.booking(event);
        assertEquals(1,service.inbox(owner,null,0,20).total());
    }

    @Test void rollbackAllowsReplay() {
        var event = booking();
        tx.executeWithoutResult(status -> {
            consumer.booking(event);
            assertEquals(1,service.inbox(owner,null,0,20).total());
            status.setRollbackOnly();
        });
        assertEquals(0,service.inbox(owner,null,0,20).total());
        consumer.booking(event);
        assertEquals(1,service.inbox(owner,null,0,20).total());
    }

    @Test void eventTimeThenIdDeterminePageOrderAcrossTopics() {
        consumer.booking(booking());
        var first = service.inbox(owner,null,0,1).items().getFirst();
        consumer.booking(booking());
        consumer.payment(new ConsumerRecord<>("test-phase53-events",0,0,"42",
            envelope("PaymentSuccessful",UUID.randomUUID(),user).replace(TIME,"2026-12-17T09:30:00Z")));
        var page = service.inbox(owner,null,0,2);
        assertEquals(3,page.total());
        assertEquals(2,page.items().size());
        assertEquals(first,page.items().getLast());
        assertEquals(Instant.parse(TIME),first.createdAt());
        assertEquals("PaymentSuccessful",service.inbox(owner,null,1,2).items().getFirst().notificationType());
        assertTrue(service.inbox(owner,null,2,2).items().isEmpty());
    }

    @Test void readTimeIsUtcStableAndPreservedOnReplay() {
        var record = booking();
        consumer.booking(record);
        var notice = service.inbox(owner,true,0,20).items().getFirst();
        long id = Long.parseLong(notice.notificationId());
        assertNull(notice.readAt());
        var read = service.read(owner,id);
        consumer.booking(record);
        assertEquals(read,service.read(owner,id));
        assertEquals(0,service.inbox(owner,true,0,20).total());
        assertEquals(List.of(read),service.inbox(owner,false,0,20).items());
        var stored = jdbc.queryForObject("SELECT read_at FROM notifications WHERE notification_id=?",LocalDateTime.class,id);
        assertEquals(stored.toInstant(ZoneOffset.UTC),read.readAt());
    }

    @Test void foreignAndMissingNotificationsAreConcealed() {
        consumer.booking(booking());
        long id = Long.parseLong(service.inbox(owner,null,0,20).items().getFirst().notificationId());
        var other = jwt(user + 1);
        authenticate(other);
        assertEquals(0,service.inbox(other,null,0,20).total());
        assertEquals(404,assertThrows(ApiFailure.class,() -> service.read(other,id)).status);
        assertEquals(404,assertThrows(ApiFailure.class,() -> service.read(other,Long.MAX_VALUE)).status);
        assertNull(repository.findByNotificationIdAndUserId(id,user).orElseThrow().view().readAt());
    }

    @Test void replayOfReturnProducesOneNoticeForOwner() {
        var record = new ConsumerRecord<>("test-phase53-events",0,0,"42",
            envelope("VehicleReturned",UUID.randomUUID(),user));
        consumer.booking(record);
        consumer.booking(record);
        var inbox = service.inbox(owner,null,0,20);
        assertEquals(1,inbox.total());
        assertEquals("VehicleReturned",inbox.items().getFirst().notificationType());
    }
}
