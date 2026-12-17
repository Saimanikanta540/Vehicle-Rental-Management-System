package com.wtn.payment;

import com.sun.net.httpserver.HttpServer;
import com.wtn.payment.entity.Payment;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.test.util.ReflectionTestUtils;
import com.wtn.payment.repository.PaymentRepository;
import java.util.concurrent.atomic.AtomicInteger;
import com.wtn.payment.service.*;
import com.wtn.payment.dto.PaymentDtos.Request;
import tools.jackson.databind.json.JsonMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {"events.enabled=false",
    "eureka.client.enabled=false",
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration"})
class PaymentHttpTest {
    private static final String KEY = UUID.randomUUID().toString();
    static HttpServer peer;
    @LocalServerPort int port;
    @Autowired RefundService refunds;
    @Autowired BookingClient bookings;
    @Autowired EventLog events;
    @Autowired JsonMapper json;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean PaymentRepository payments;
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean TransactionTemplate tx;
    static final AtomicInteger outages = new AtomicInteger();
    final HttpClient client = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) throws Exception {
        registry.add("services.internal-key", () -> KEY);
        peer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        peer.createContext("/internal/bookings/", exchange -> {
            try (exchange) {
                String id = exchange.getRequestURI().getPath().substring("/internal/bookings/".length());
                String status = "3".equals(id) ? "CANCELLED" : "PENDING_PAYMENT";
                var body = """
                    {"bookingId":"%s","customerId":"%s","bookingStatus":"%s","totalAmount":"7500.00",
                     "currency":"INR","expiresAt":"%s","version":0}
                    """.formatted(id, "2".equals(id) ? "8" : "7", status,
                        "4".equals(id) ? Instant.EPOCH : Instant.now().plusSeconds(300)).getBytes();
                int code = switch (id) {
                    case "5" -> 404;
                    case "6" -> outages.getAndIncrement() < 2 ? 503 : 200;
                    default -> 200;
                };
                if (!KEY.equals(exchange.getRequestHeaders().getFirst("X-Profile-Key"))) code = 403;
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(code, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        peer.start();
        registry.add("spring.cloud.discovery.client.simple.instances.booking-service[0].uri",
            () -> "http://127.0.0.1:" + peer.getAddress().getPort());
    }

    @AfterAll static void close() { peer.stop(0); }

    @BeforeEach
    void tokens() {
        for (String role : List.of("CUSTOMER", "ADMIN", "STAFF")) {
            String value = role.toLowerCase(Locale.ROOT);
            when(decoder.decode(value)).thenReturn(Jwt.withTokenValue(value).header("alg","RS256")
                .issuer("auth-service").audience(List.of("vehicle-rental")).subject("7").claim("role", role).build());
        }
        when(tx.execute(any())).thenAnswer(i -> ((TransactionCallback<?>) i.getArgument(0)).doInTransaction(null));
        when(payments.now()).thenReturn(LocalDateTime.now(ZoneOffset.UTC));
        when(payments.saveAndFlush(any(Payment.class))).thenAnswer(i -> {
            Payment payment = i.getArgument(0);
            ReflectionTestUtils.setField(payment, "paymentId", 91L);
            return payment;
        });
        when(decoder.decode("bad")).thenThrow(new BadJwtException("Invalid"));
    }

    final UUID key = UUID.randomUUID();

    HttpResponse<String> pay(String token, int booking, String extra) throws Exception {
        String body = "{\"bookingId\":\"" + booking + "\",\"paymentMethod\":\"SIMULATED\"" + extra + "}";
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/payments"))
            .header("Idempotency-Key", key.toString()).header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) request.header("Authorization", "Bearer " + token);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test void lookupUsesBookingThreeEvenWhenPaymentIdIsOne() throws Exception {
        var payment = new Payment(3, 7, new java.math.BigDecimal("7500.00"), key.toString(),
            LocalDateTime.now(ZoneOffset.UTC));
        ReflectionTestUtils.setField(payment, "paymentId", 1L);
        payment.settle(false);
        when(payments.findByBookingId(3L)).thenReturn(Optional.of(payment));
        var request = HttpRequest.newBuilder().header("Authorization","Bearer customer");
        String base = "http://127.0.0.1:" + port + "/api/payments/";
        var missing = client.send(request.uri(URI.create(base + "1")).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(404,missing.statusCode());
        assertEquals("NOT_FOUND",json.readTree(missing.body()).path("code").stringValue());
        var found = client.send(request.uri(URI.create(base + "3")).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200,found.statusCode());
        var body = json.readTree(found.body());
        assertEquals("1",body.path("paymentId").stringValue());
        assertEquals("3",body.path("bookingId").stringValue());
    }

    @Test void customerPaysAuthoritativeAmount() throws Exception {
        var result = pay("customer", 1, "");
        assertEquals(202, result.statusCode(), result.body());
        assertTrue(result.body().contains("SUCCESSFUL"));
        assertTrue(result.body().contains("7500.00"));
    }

    @Test void transientFailuresCanRetrySameKey() throws Exception {
        assertEquals(503, pay("customer", 6, "").statusCode());
        assertEquals(503, pay("customer", 6, "").statusCode());
        assertEquals(202, pay("customer", 6, "").statusCode());
        verify(payments).saveAndFlush(any(Payment.class));
    }

    @Test void rejectsClientAmountIdentityAndOutcome() throws Exception {
        for (String field : List.of("amount","customerId","paymentStatus","cardNumber")) {
            assertEquals(400, pay("customer", 1, ",\"" + field + "\":\"1\"").statusCode());
        }
        verifyNoInteractions(payments);
    }

    @Test void rejectsMissingOrForeignBooking() throws Exception {
        assertEquals(404, pay("customer", 2, "").statusCode());
        assertEquals(404, pay("customer", 5, "").statusCode());
    }

    @Test void rejectsCancelledAndElapsed() throws Exception {
        assertEquals(409, pay("customer", 3, "").statusCode());
        assertEquals(409, pay("customer", 4, "").statusCode());
    }

    @Test void customerOnly() throws Exception {
        assertEquals(401, pay(null, 1, "").statusCode());
        assertEquals(401, pay("bad", 1, "").statusCode());
        assertEquals(403, pay("admin", 1, "").statusCode());
        assertEquals(403, pay("staff", 1, "").statusCode());
    }

    @Test void localDeclineQueuesFailureWithoutInvoice() {
        var env = new org.springframework.mock.env.MockEnvironment().withProperty("payment.simulate-decline","true");
        env.setActiveProfiles("local");
        var service = new PaymentService(payments, bookings, jdbc, tx, json, events, env);
        var result = service.pay(decoder.decode("customer"),key,new Request(1,"SIMULATED"));
        assertEquals("FAILED",result.paymentStatus());
        verify(jdbc, never()).update(contains("INTO invoices"),any(Object[].class));
        verify(jdbc).update(contains("INTO outbox"),anyString(),eq("payment-events"),eq("1"),
            contains("PaymentFailed"));
    }

    @Test void refundRequiresReleasedBookingAndMatchesOriginalCharge() {
        var payment = new Payment(3,7,new java.math.BigDecimal("7500.00"),key.toString(),LocalDateTime.now());
        ReflectionTestUtils.setField(payment,"paymentId",91L);
        payment.settle(false);
        when(payments.lock(91L)).thenReturn(Optional.of(payment));
        doAnswer(i -> {
            ((java.util.function.Consumer<?>) i.getArgument(0)).accept(null);
            return null;
        }).when(tx).executeWithoutResult(any());
        when(jdbc.update(contains("INTO inbox"),anyString(),anyString())).thenReturn(1,0);
        var event = new EventLog.Event(UUID.randomUUID(),"RefundRequested",1,Instant.now(),"booking-service",
            key,"3",2,Map.of("bookingId","3","customerId","7","paymentId","91",
            "amount","7500.00","currency","INR","reasonCode","CANCELLED"));
        var body = json.writeValueAsString(event);
        var record = new ConsumerRecord<>("test-phase52-events",0,0,"91",body);
        assertThrows(IllegalArgumentException.class, () ->
            refunds.receive(new ConsumerRecord<>("test-phase52-events",0,0,"91",body.replace("\"3\"","\"1\""))));
        refunds.receive(record);
        refunds.receive(record);
        verify(jdbc).update(contains("INTO reversals"),eq(91L),anyString(),any(LocalDateTime.class));
        verify(jdbc).update(contains("INTO outbox"),anyString(),eq("payment-events"),eq("3"),
            contains("PaymentRefunded"));
    }
}
