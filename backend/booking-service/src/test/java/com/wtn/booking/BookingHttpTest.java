package com.wtn.booking;

import com.sun.net.httpserver.HttpServer;
import com.wtn.booking.entity.Booking;
import com.wtn.booking.dto.BookingDtos.Quote;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.test.util.ReflectionTestUtils;
import com.wtn.booking.repository.BookingRepository;
import com.wtn.booking.service.*;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import tools.jackson.databind.json.JsonMapper;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cloud.client.discovery.simple.SimpleDiscoveryProperties;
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
class BookingHttpTest {
    private static final String KEY = UUID.randomUUID().toString();
    private static final LocalDate START = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(2);
    static HttpServer peer;
    @LocalServerPort int port;
    @Autowired SimpleDiscoveryProperties discovery;
    @Autowired BookingEvents events;
    @Autowired JsonMapper json;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean BookingRepository bookings;
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean TransactionTemplate tx;
    @MockitoBean FleetGates gates;
    final HttpClient client = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) throws Exception {
        registry.add("services.internal-key", () -> KEY);
        peer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        peer.createContext("/api/users/", exchange -> {
            try (exchange) {
                boolean ok = "Bearer customer".equals(exchange.getRequestHeaders().getFirst("Authorization"));
                var body = "{\"userId\":\"7\",\"version\":1}".getBytes();
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(ok ? 200 : 401, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        peer.createContext("/internal/vehicles/", exchange -> {
            try (exchange) {
                String id = exchange.getRequestURI().getPath().substring("/internal/vehicles/".length());
                String status = switch (id) {
                    case "2" -> "MAINTENANCE";
                    case "3" -> "RETIRED";
                    default -> "AVAILABLE";
                };
                var body = """
                    {"vehicleId":"%s","pricePerDay":"2500.00","currency":"INR","availabilityStatus":"%s",
                     "vehicleName":"Creta","version":2}
                    """.formatted(id, status).getBytes();
                boolean ok = KEY.equals(exchange.getRequestHeaders().getFirst("X-Profile-Key"));
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(!ok ? 403 : id.equals("4") ? 404 : 200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        peer.start();
        for (String service : List.of("vehicle", "user")) {
            registry.add("spring.cloud.discovery.client.simple.instances." + service + "-service[0].uri",
                () -> "http://127.0.0.1:" + peer.getAddress().getPort());
        }
    }

    @AfterAll static void close() { peer.stop(0); }

    @BeforeEach
    void tokens() {
        for (String role : List.of("CUSTOMER", "ADMIN", "STAFF")) {
            String value = role.toLowerCase(Locale.ROOT);
            when(decoder.decode(value)).thenReturn(Jwt.withTokenValue(value).header("alg","RS256")
                .issuer("auth-service").audience(List.of("vehicle-rental")).subject("7").claim("role", role).build());
        }
        when(decoder.decode("bad")).thenThrow(new BadJwtException("Invalid"));
    }

    String window(long vehicle, LocalDate start, LocalDate end) {
        return """
            {"vehicleId":"%d","pickupDate":"%s","returnDate":"%s"}
            """.formatted(vehicle, start, end).strip();
    }

    HttpResponse<String> post(String path, String token, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("Idempotency-Key", UUID.randomUUID().toString()).header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) request.header("Authorization", "Bearer " + token);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    int quote(long vehicle, LocalDate start, LocalDate end) throws Exception {
        return post("/api/bookings/quote", "customer", window(vehicle, start, end)).statusCode();
    }

    @Test void createUsesCustomerAndPriceSnapshot() throws Exception {
        var now = LocalDateTime.of(2026, 1, 1, 10, 0);
        when(bookings.now()).thenReturn(now);
        when(tx.execute(any())).thenAnswer(call -> {
            TransactionCallback<?> action = call.getArgument(0);
            return action.doInTransaction(null);
        });
        when(bookings.saveAndFlush(any(Booking.class))).thenAnswer(call -> {
            Booking booking = call.getArgument(0);
            ReflectionTestUtils.setField(booking, "bookingId", 42L);
            return booking;
        });
        String body = window(1, START, START.plusDays(3))
            .replace("}", ",\"expectedDailyRate\":\"2500.00\",\"currency\":\"INR\"}");
        var result = post("/api/bookings", "customer", body);
        assertEquals(201, result.statusCode());
        assertEquals("/api/bookings/42", result.headers().firstValue("Location").orElseThrow());
        assertTrue(result.body().contains("\"customerId\":\"7\""));
        assertTrue(result.body().contains("\"totalAmount\":\"7500.00\""));
        assertTrue(result.body().contains("\"bookingStatus\":\"PENDING_PAYMENT\""));
        assertTrue(result.body().contains("2026-01-01T10:15:00Z"));
        verify(bookings).conflicts(List.of(1L), START, START.plusDays(3));
    }

    @Test void rejectsOverlapBeforeInsert() throws Exception {
        when(tx.execute(any())).thenAnswer(call -> {
            TransactionCallback<?> action = call.getArgument(0);
            return action.doInTransaction(null);
        });
        when(bookings.conflicts(List.of(1L), START, START.plusDays(3))).thenReturn(List.of(1L));
        String body = window(1, START, START.plusDays(3))
            .replace("}", ",\"expectedDailyRate\":\"2500.00\",\"currency\":\"INR\"}");
        assertEquals(409, post("/api/bookings", "customer", body).statusCode());
        verify(bookings, never()).saveAndFlush(any());
    }

    @Test void internalAvailabilityRequiresServiceKey() throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/internal/availability"))
            .header("Content-Type", "application/json").header("X-Profile-Key", KEY)
            .POST(HttpRequest.BodyPublishers.ofString(window(1, START, START.plusDays(1))
                .replace("\"vehicleId\":\"1\"", "\"vehicleIds\":[1]")));
        assertEquals(200, client.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode());
        var denied = request.setHeader("X-Profile-Key", "wrong").build();
        assertTrue(Set.of(401,403).contains(client.send(denied, HttpResponse.BodyHandlers.discarding()).statusCode()));
    }

    @Test void foreignCustomerIsDenied() throws Exception {
        var booking = mock(Booking.class);
        when(booking.customerId()).thenReturn(8L);
        when(bookings.findById(42L)).thenReturn(Optional.of(booking));
        String base = "http://127.0.0.1:" + port + "/api/bookings/";
        var get = HttpRequest.newBuilder(URI.create(base + "42")).header("Authorization", "Bearer customer");
        var discard = HttpResponse.BodyHandlers.discarding();
        assertEquals(404, client.send(get.build(), discard).statusCode());
        assertEquals(403, client.send(get.uri(URI.create(base + "customer/8")).build(), discard).statusCode());
        var cancel = get.uri(URI.create(base + "42/cancel")).header("Idempotency-Key", UUID.randomUUID().toString())
            .header("Content-Type", "application/json").PUT(HttpRequest.BodyPublishers.ofString("{\"reason\":\"change\"}"));
        assertEquals(404, client.send(cancel.build(), discard).statusCode());
    }

    @Test void threeDayServerQuote() throws Exception {
        var result = post("/api/bookings/quote", "customer", window(1, START, START.plusDays(3)));
        assertEquals(200, result.statusCode());
        assertTrue(result.body().contains("\"days\":3"));
        assertTrue(result.body().contains("\"totalAmount\":\"7500.00\""));
    }

    @Test void rejectsInvalidIntervals() throws Exception {
        assertEquals(422, quote(1, START, START));
        assertEquals(422, quote(1, START, START.minusDays(1)));
        assertEquals(422, quote(1, START.minusDays(5), START));
    }

    @Test void rejectsUnavailableAndMissingVehicles() throws Exception {
        assertEquals(409, quote(2, START, START.plusDays(1)));
        assertEquals(409, quote(3, START, START.plusDays(1)));
        assertEquals(404, quote(4, START, START.plusDays(1)));
    }

    @Test void enforcesJwtRoleAndPrivateEndpoint() throws Exception {
        String body = window(1, START, START.plusDays(1));
        for (String token : new String[]{null, "bad", "staff", "admin"}) {
            assertEquals(token == null || token.equals("bad") ? 401 : 403,
                post("/api/bookings/quote", token, body).statusCode());
        }
        assertEquals(403, post("/internal/availability", "customer", "{}").statusCode());
    }

    @Test void rejectsChangedRateAndClientAssignedFields() throws Exception {
        String body = window(1, START, START.plusDays(2)).replace("}", ",\"expectedDailyRate\":\"10.00\",\"currency\":\"INR\"}");
        assertEquals(409, post("/api/bookings", "customer", body).statusCode());
        for (String field : List.of("customerId","role","totalAmount","bookingStatus")) {
            var poisoned = body.replace("}", ",\"" + field + "\":\"9\"}");
            assertEquals(400, post("/api/bookings", "customer", poisoned).statusCode());
        }
        verifyNoInteractions(tx);
    }

    @Test void unavailableDependenciesFailClosed() throws Exception {
        for (String service : List.of("user-service", "vehicle-service")) {
            var saved = discovery.getInstances().remove(service);
            try {
                String body = window(1, START, START.plusDays(2))
                    .replace("}", ",\"expectedDailyRate\":\"2500.00\",\"currency\":\"INR\"}");
                assertEquals(503, post("/api/bookings", "customer", body).statusCode());
                verifyNoInteractions(tx);
            } finally {
                discovery.getInstances().put(service, saved);
            }
        }
    }

    @Test void paymentSnapshotRequiresInternalKey() throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/internal/bookings/1"))
            .header("Authorization","Bearer customer");
        assertEquals(403, client.send(request.build(), HttpResponse.BodyHandlers.ofString()).statusCode());
        request.header("X-Profile-Key",KEY);
        assertEquals(404, client.send(request.build(), HttpResponse.BodyHandlers.ofString()).statusCode());
    }

    @Test void invalidEventsNeverReachTransaction() {
        var valid = new EventLog.Event(UUID.randomUUID(),"PaymentSuccessful",1,Instant.now(),"payment-service",
            UUID.randomUUID(),"91",1,Map.of("bookingId","42","customerId","7","paymentId","91",
            "amount","7500.00","currency","INR"));
        var body = json.writeValueAsString(valid);
        for (var bad : List.of("{}",body.replace("7500.00","-1.00"),body.replace("INR","USD"),
                body.replace("PaymentSuccessful","Unsupported"),body.replace("payment-service","other"),
                body.replace("\"schemaVersion\":1","\"schemaVersion\":2"))) {
            assertThrows(IllegalArgumentException.class, () ->
                events.receive(new ConsumerRecord<>("test-phase52-events",0,0,"42",bad)));
        }
        events.receive(new ConsumerRecord<>("test-phase52-events",0,0,"42",body));
        verify(tx).executeWithoutResult(any());
    }

    @Test void matchingSuccessConfirmsOnceAndQueuesConfirmation() {
        var valid = new EventLog.Event(UUID.randomUUID(),"PaymentSuccessful",1,Instant.now(),"payment-service",
            UUID.randomUUID(),"91",1,Map.of("bookingId","42","customerId","7","paymentId","91",
            "amount","7500.00","currency","INR"));
        var record = new ConsumerRecord<>("test-phase52-events",0,0,"42",json.writeValueAsString(valid));
        doAnswer(i -> {
            ((java.util.function.Consumer<?>) i.getArgument(0)).accept(null);
            return null;
        }).when(tx).executeWithoutResult(any());
        when(jdbc.update(contains("INTO inbox"),anyString(),anyString())).thenReturn(1,0);
        when(jdbc.queryForList(contains("SELECT vehicle_id"),eq(Long.class),eq(42L))).thenReturn(List.of(1L));
        when(jdbc.update(contains("INTO booking_payments"),any(Object[].class))).thenReturn(1);
        var booking = mock(Booking.class);
        when(bookings.findById(42L)).thenReturn(Optional.of(booking));
        when(booking.view(any())).thenReturn(new com.wtn.booking.dto.BookingDtos.View("42","7","1",START,
            START.plusDays(3),3,"2500.00","INR","7500.00",Booking.Status.PENDING_PAYMENT,
            Instant.now().plusSeconds(60),null,0,null,null));
        when(bookings.confirm(42L,91L)).thenReturn(1);
        events.receive(record);
        events.receive(record);
        verify(bookings).confirm(42L,91L);
        verify(jdbc).update(contains("INTO outbox"),anyString(),eq("booking-events"),eq("42"),
            contains("BookingConfirmed"));
    }

    HttpResponse<String> handover(String action, String token, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/bookings/42/" + action))
            .header("Content-Type","application/json").header("Idempotency-Key",UUID.randomUUID().toString())
            .PUT(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) request.header("Authorization","Bearer " + token);
        return client.send(request.build(),HttpResponse.BodyHandlers.ofString());
    }

    Booking rental(Booking.Status status, Long payment, LocalDate day, long vehicle) {
        var now = LocalDateTime.of(2026,12,17,18,30); // Midnight in Kolkata
        var quote = new Quote(Long.toString(vehicle),day,day.plusDays(1),1,"2500.00","INR","2500.00");
        var rental = new Booking(7,quote,now,15);
        ReflectionTestUtils.setField(rental,"bookingId",42L);
        ReflectionTestUtils.setField(rental,"paymentId",payment);
        ReflectionTestUtils.setField(rental,"bookingStatus",status);
        when(bookings.findById(42L)).thenReturn(Optional.of(rental));
        when(bookings.now()).thenReturn(now);
        doAnswer(i -> ((TransactionCallback<?>)i.getArgument(0)).doInTransaction(null)).when(tx).execute(any());
        return rental;
    }

    @Test void onlyStaffAndAdminCanHandleVehicles() throws Exception {
        for (String action : List.of("pickup","return")) {
            assertEquals(401,handover(action,null,"{}").statusCode());
            assertEquals(403,handover(action,"customer","{}").statusCode());
            assertEquals(404,handover(action,"staff","{}").statusCode());
            assertEquals(400,handover(action,"admin","{\"staffId\":99}").statusCode());
            assertEquals(400,handover(action,"staff","{\"notes\":\"" + "x".repeat(501) + "\"}").statusCode());
        }
    }

    @Test void paidPickupAtLocalMidnightAndReturnProtectNotes() throws Exception {
        var rental = rental(Booking.Status.CONFIRMED,91L,LocalDate.of(2026,12,18),1);
        var pickup = handover("pickup","staff","{\"notes\":\"Private\"}");
        assertEquals(200,pickup.statusCode(),pickup.body());
        assertTrue(pickup.body().contains("PICKED_UP"));
        assertTrue(pickup.body().contains("2026-12-17T18:30:00Z"));
        assertTrue(pickup.body().contains("Private"));
        assertEquals(409,handover("pickup","staff","{}").statusCode());
        var result = handover("return","admin","{}");
        assertEquals(200,result.statusCode(),result.body());
        assertTrue(result.body().contains("RETURNED"));
        assertEquals(409,handover("return","staff","{}").statusCode());
        var customer = json.writeValueAsString(rental.view(bookings.now()));
        assertTrue(customer.contains("returnedAt"));
        assertFalse(customer.contains("Private") || customer.contains("StaffId"));
        verify(jdbc).update(contains("INTO outbox"),anyString(),eq("booking-events"),eq("42"),
            contains("VehicleReturned"));
    }

    @Test void rejectsUnpaidAndInvalidTransitions() throws Exception {
        for (var status : List.of(Booking.Status.PENDING_PAYMENT,Booking.Status.CANCELLED,
                Booking.Status.EXPIRED,Booking.Status.RETURNED,Booking.Status.CONFIRMED)) {
            rental(status,null,LocalDate.of(2026,12,18),1);
            assertEquals(409,handover("pickup","staff","{}").statusCode());
            assertEquals(409,handover("return","admin","{}").statusCode());
        }
        verify(bookings,never()).flush();
    }

    @Test void rejectsEarlyLateBlockedOrAlreadyOut() throws Exception {
        var today = LocalDate.of(2026,12,18);
        for (var day : List.of(today.minusDays(1), today.plusDays(1))) {
            rental(Booking.Status.CONFIRMED,91L,day,1);
            assertEquals(409,handover("pickup","admin","{}").statusCode());
        }
        for (long vehicle : List.of(2L,3L)) {
            rental(Booking.Status.CONFIRMED,91L,today,vehicle);
            assertEquals(409,handover("pickup","staff","{}").statusCode());
        }
        rental(Booking.Status.CONFIRMED,91L,today,1);
        when(bookings.existsByVehicleIdAndBookingStatus(1L,Booking.Status.PICKED_UP)).thenReturn(true);
        assertEquals(409,handover("pickup","staff","{}").statusCode());
        verify(bookings,never()).flush();
    }

    static final String FEEDBACK = "/api/bookings/42/feedback";
    static final String REPORT = "/api/bookings/reports/summary";

    @Test void feedbackRequiresCustomer() throws Exception {
        assertEquals(401, post(FEEDBACK, null, "{}").statusCode());
        for (String role : List.of("admin", "staff")) {
            assertEquals(403, post(FEEDBACK, role, "{\"rating\":5}").statusCode());
        }
    }

    @Test void feedbackRejectsInvalidFields() throws Exception {
        for (String rating : List.of("null", "0", "6", "2.5", "\"4\"", "true", "4294967297")) {
            assertEquals(400, post(FEEDBACK, "customer", "{\"rating\":" + rating + "}").statusCode(), rating);
        }
        for (String body : List.of("{}", "{\"rating\":5,\"customerId\":7}",
                json.writeValueAsString(Map.of("rating", 3, "comment", "a".repeat(501))))) {
            assertEquals(400, post(FEEDBACK, "customer", body).statusCode());
        }
    }

    @Test void feedbackAllowsOmittedCommentAndRejectsDuplicates() throws Exception {
        rental(Booking.Status.RETURNED, 91L, START, 1);
        var result = post(FEEDBACK, "customer", "{\"rating\":1}");
        assertEquals(201, result.statusCode(), result.body());
        var body = json.readTree(result.body());
        assertEquals(1, body.path("rating").intValue());
        assertEquals("2026-12-17T18:30:00Z", body.path("createdAt").stringValue());
        assertEquals(409, post(FEEDBACK, "customer", "{\"rating\":5}").statusCode());
    }

    @Test void feedbackRequiresOwnedReturnedBooking() throws Exception {
        var rental = rental(Booking.Status.PICKED_UP, 91L, START, 1);
        String body = "{\"rating\":4}";
        assertEquals(409, post(FEEDBACK, "customer", body).statusCode());
        ReflectionTestUtils.setField(rental, "customerId", 8L);
        assertEquals(404, post(FEEDBACK, "customer", body).statusCode());
        when(bookings.findById(42L)).thenReturn(Optional.empty());
        assertEquals(404, post(FEEDBACK, "customer", body).statusCode());
    }

    HttpResponse<String> summary(String token, String query) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + REPORT + query));
        if (token != null) request.header("Authorization", "Bearer " + token);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test void summaryIsAdminOnlyAndIncludesZeroCounts() throws Exception {
        String dates = "?from=2026-12-01&to=2027-01-01";
        assertEquals(401, summary(null, dates).statusCode());
        assertEquals(403, summary("customer", dates).statusCode());
        assertEquals(403, summary("staff", dates).statusCode());
        var response = summary("admin", dates);
        assertEquals(200, response.statusCode(), response.body());
        var body = json.readTree(response.body());
        assertEquals(0, body.path("total").asLong(-1));
        for (var status : Booking.Status.values()) {
            assertEquals(0, body.path("counts").path(status.name()).asLong(-1));
        }
    }

    @Test void summaryRequiresValidDates() throws Exception {
        for (String query : List.of("", "?from=2026-01-01", "?to=2026-01-01", "?from=wrong&to=2026-01-01")) {
            assertEquals(400, summary("admin", query).statusCode());
        }
        assertEquals(422, summary("admin", "?from=2026-01-01&to=2026-01-01").statusCode());
        assertEquals(422, summary("admin", "?from=2026-01-02&to=2026-01-01").statusCode());
    }
}
