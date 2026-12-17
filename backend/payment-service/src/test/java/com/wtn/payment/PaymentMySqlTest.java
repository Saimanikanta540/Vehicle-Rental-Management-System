package com.wtn.payment;

import com.wtn.payment.dto.PaymentDtos.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import com.wtn.payment.exception.ApiFailure;
import com.wtn.payment.service.*;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import tools.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="PAYMENT_TEST_DB", matches="payment_db_test")
@SpringBootTest(properties = {"events.enabled=false", "eureka.client.enabled=false",
    "spring.datasource.url=jdbc:mysql://localhost:3306/payment_db_test"})
class PaymentMySqlTest {
    @Autowired PaymentService service;
    @Autowired RefundService refunds;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @MockitoBean BookingClient client;
    @MockitoBean JwtDecoder decoder;
    final long booking = ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);
    final long customer = ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);
    final Jwt owner = token(customer);
    final Request request = new Request(booking,"SIMULATED");
    final UUID key = UUID.randomUUID();

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) {
        String key = UUID.randomUUID().toString();
        registry.add("services.internal-key", () -> key);
    }

    Jwt token(long id) {
        return Jwt.withTokenValue("customer").header("alg","RS256").subject(Long.toString(id))
            .claim("role","CUSTOMER").build();
    }

    void authenticate(Jwt jwt) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,
            List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"))));
    }

    @BeforeEach void setup() {
        authenticate(owner);
        when(client.get(booking)).thenReturn(snapshot("PENDING_PAYMENT", null));
    }

    BookingClient.Snapshot snapshot(String status, String payment) {
        return new BookingClient.Snapshot(Long.toString(booking),owner.getSubject(),status,
            new BigDecimal("7500.00"),"INR",payment,Instant.now().plusSeconds(300));
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    <T> List<T> race(List<Supplier<T>> actions) throws Exception {
        var barrier = new CyclicBarrier(actions.size());
        try (var pool = Executors.newFixedThreadPool(actions.size())) {
            List<Future<T>> futures = new ArrayList<>();
            for (var action : actions) {
                futures.add(pool.submit(() -> {
                    authenticate(owner);
                    try {
                        barrier.await(10, TimeUnit.SECONDS);
                        return action.get();
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                }));
            }
            List<T> results = new ArrayList<>();
            for (var future : futures) results.add(future.get(45, TimeUnit.SECONDS));
            return results;
        }
    }

    int count(String type) {
        return jdbc.queryForObject("""
            SELECT COUNT(*) FROM outbox WHERE partition_key=? AND envelope->>'$.eventType'=?
            """, Integer.class, Long.toString(booking),type);
    }

    @Test void ownerRetrievesPaymentAndInvoiceByBookingId() {
        var created = service.pay(owner,key,request);
        assertEquals("SUCCESSFUL",created.paymentStatus());
        assertEquals(Long.toString(booking),created.bookingId());
        assertNotEquals(created.bookingId(),created.paymentId());
        assertEquals(created,service.get(owner,booking));
        var invoice = service.invoice(owner,booking);
        assertEquals(created.bookingId(),invoice.bookingId());
        assertEquals(created.paymentId(),invoice.paymentId());
        assertEquals("INV-" + created.paymentId(),invoice.invoiceNumber());
        assertEquals(created.amount(),invoice.amount());
    }

    @Test void otherCustomerCannotReadPaymentOrInvoice() {
        service.pay(owner,key,request);
        var other = token(customer + 1);
        authenticate(other);
        assertEquals(404,assertThrows(ApiFailure.class,() -> service.get(other,booking)).status);
        assertEquals(404,assertThrows(ApiFailure.class,() -> service.invoice(other,booking)).status);
    }

    @Test void missingPaymentReturnsNotFoundForBothLookups() {
        assertEquals(404,assertThrows(ApiFailure.class,() -> service.get(owner,booking)).status);
        assertEquals(404,assertThrows(ApiFailure.class,() -> service.invoice(owner,booking)).status);
    }

    @Test void simultaneousIdenticalRequestsReplayOneInvoice() throws Exception {
        Supplier<View> pay = () -> service.pay(owner,key,request);
        var results = race(List.of(pay,pay));
        assertEquals(results.getFirst(),results.getLast());
        assertEquals(results.getFirst(),service.get(owner,booking));
        var invoice = service.invoice(owner,booking);
        assertEquals("7500.00",invoice.amount());
        assertEquals(invoice.issuedAt(), results.getFirst().transactionDate());
        assertEquals(1,count("PaymentSuccessful"));
        assertEquals(409,assertThrows(ApiFailure.class,() ->
            service.pay(owner,key,new Request(booking+1,"SIMULATED"))).status);
        assertEquals(404,assertThrows(ApiFailure.class,() -> service.get(token(customer+1),booking)).status);
    }

    @Test void differentKeysCannotDoubleCharge() throws Exception {
        Supplier<Integer> pay = () -> {
            try {
                service.pay(owner,UUID.randomUUID(),request);
                return 202;
            } catch (DataIntegrityViolationException duplicate) {
                return 409;
            }
        };
        assertEquals(List.of(202,409),race(List.of(pay,pay)).stream().sorted().toList());
        assertEquals(1,count("PaymentSuccessful"));
    }

    ConsumerRecord<String,String> reversal(View view) {
        var event = new EventLog.Event(UUID.randomUUID(),"RefundRequested",1,Instant.now(),"booking-service",
            UUID.randomUUID(),view.bookingId(),2,Map.of("bookingId",view.bookingId(),"customerId",owner.getSubject(),
            "paymentId",view.paymentId(),"amount",view.amount(),"currency","INR","reasonCode","CANCELLED"));
        return new ConsumerRecord<>("test-phase52-events",0,0,view.paymentId(),json.writeValueAsString(event));
    }

    @Test void concurrentRefundAndReplayReverseOnlyOnce() throws Exception {
        var result = service.pay(owner,key,request);
        var event = reversal(result);
        assertThrows(IllegalArgumentException.class,() -> refunds.receive(event));
        when(client.get(booking)).thenReturn(snapshot("CANCELLED",result.paymentId()));
        race(List.of(() -> { refunds.receive(event); return true; },
            () -> { refunds.receive(reversal(result)); return true; }));
        refunds.receive(event);
        assertEquals(1,count("PaymentRefunded"));
        assertEquals("REFUNDED",service.invoice(owner,booking).refundStatus());
        assertEquals(result,service.pay(owner,key,request));
    }

    @Test void brokerFailureLeavesDurablePendingRowForNewRelay() {
        service.pay(owner,key,request);
        // Keep the relay scoped to this test's row without changing older test records.
        var scoped = spy(jdbc);
        doAnswer(i -> jdbc.query(i.<String>getArgument(0).replace("WHERE published_at IS NULL",
                "WHERE partition_key='" + booking + "' AND published_at IS NULL"),
                i.<org.springframework.jdbc.core.RowMapper<?>>getArgument(1)))
            .when(scoped).query(anyString(),any(org.springframework.jdbc.core.RowMapper.class));
        KafkaTemplate<String,String> kafka = mock(KafkaTemplate.class);
        when(kafka.send(eq("payment-events"),eq(Long.toString(booking)),anyString()))
            .thenReturn(CompletableFuture.failedFuture(new RuntimeException()), CompletableFuture.completedFuture(null));
        new EventRelay(scoped,tx,kafka).publish();
        assertEquals(1,jdbc.update("""
            UPDATE outbox SET next_attempt_at=UTC_TIMESTAMP(6)
            WHERE partition_key=? AND published_at IS NULL AND attempts=1
            """,Long.toString(booking)));
        new EventRelay(scoped,tx,kafka).publish();
        assertEquals(1,jdbc.queryForObject("""
            SELECT COUNT(*) FROM outbox WHERE partition_key=? AND published_at IS NOT NULL AND attempts=2
            """,Integer.class,Long.toString(booking)));
    }
}
