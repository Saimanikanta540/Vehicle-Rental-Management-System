package com.wtn.gateway;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cloud.client.discovery.simple.reactive.SimpleReactiveDiscoveryProperties;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import reactor.core.publisher.Mono;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "eureka.client.enabled=false")
class GatewayTest {
    static final List<HttpServer> peers = new ArrayList<>();
    @LocalServerPort int port;
    @Autowired SimpleReactiveDiscoveryProperties discovery;
    @MockitoBean ReactiveJwtDecoder decoder;
    final HttpClient client = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void destinations(DynamicPropertyRegistry registry) throws Exception {
        for (String service : List.of("auth", "user", "vehicle", "booking", "payment", "notification")) {
            var peer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            peers.add(peer);
            String path = "/api/" + (service.equals("auth") ? service : service + "s");
            peer.createContext(path, exchange -> {
                try (exchange) {
                    String uri = exchange.getRequestURI().toString();
                    var headers = exchange.getRequestHeaders();
                    int status = uri.endsWith("/register") ? 201 : uri.endsWith("/users/2") ? 403
                        : uri.endsWith("/login?invalid=true") ? 400 : 200;
                    if (headers.containsKey("X-Profile-Key") || headers.containsKey("X-User-Id")
                            || headers.containsKey("X-Role")) status = 500;
                    String echo = exchange.getRequestMethod() + " " + uri + " "
                        + headers.getFirst("Authorization") + " " + headers.getFirst("Idempotency-Key")
                        + " " + new String(exchange.getRequestBody().readAllBytes());
                    byte[] body = echo.getBytes();
                    exchange.getResponseHeaders().add("ETag", "\"1\"");
                    exchange.sendResponseHeaders(status, body.length);
                    exchange.getResponseBody().write(body);
                }
            });
            registry.add("spring.cloud.discovery.client.simple.instances." + service + "-service[0].uri",
                () -> "http://127.0.0.1:" + peer.getAddress().getPort());
            peer.start();
        }
    }

    @AfterAll
    static void close() {
        peers.forEach(peer -> peer.stop(0));
    }

    @BeforeEach
    void tokens() {
        for (String role : List.of("ADMIN", "STAFF", "CUSTOMER")) {
            when(decoder.decode(role)).thenReturn(Mono.just(token(role, 300)));
        }
        when(decoder.decode("invalid")).thenReturn(Mono.error(new BadJwtException("invalid")));
        var result = SecurityConfig.validator("test").validate(token("CUSTOMER", -1));
        when(decoder.decode("expired")).thenReturn(Mono.error(new JwtValidationException("expired", result.getErrors())));
    }

    Jwt token(String role, int lifetime) {
        Instant now = Instant.now();
        return Jwt.withTokenValue(role).header("alg", "RS256").header("kid", "test")
            .subject("1").claim("jti", UUID.randomUUID().toString())
            .claim("role", role).issuer("auth-service").audience(List.of("vehicle-rental"))
            .issuedAt(now.minusSeconds(30)).expiresAt(now.plusSeconds(lifetime)).build();
    }

    HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
    }

    HttpResponse<String> send(String method, String path, String role) throws Exception {
        var builder = request(path).header("X-Role", "ADMIN").header("X-User-Id", "2")
            .header("X-Profile-Key", "spoof").header("Idempotency-Key", "test-id");
        if (role != null) builder.header("Authorization", "Bearer " + role);
        var body = method.equals("GET") ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString("{}");
        return client.send(builder.method(method, body).build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void publicRegistrationAndLoginPreserveResponses() throws Exception {
        var created = send("POST", "/api/auth/register", null);
        assertEquals(201, created.statusCode());
        assertEquals("POST /api/auth/register null test-id {}", created.body());
        assertEquals(200, send("POST", "/api/auth/login", null).statusCode());
        var login = send("POST", "/api/auth/login?invalid=true", null);
        assertEquals(400, login.statusCode());
        assertEquals("POST /api/auth/login?invalid=true null test-id {}", login.body());
    }

    @Test
    void customerCanBrowseWithOnlyAnAuthServiceBearerToken() throws Exception {
        var customer = token("CUSTOMER", 870);
        assertFalse(SecurityConfig.validator("test").validate(customer).hasErrors());
        when(decoder.decode("customer-token")).thenReturn(Mono.just(customer));
        for (String path : List.of("/api/vehicles", "/api/vehicles/1")) {
            var get = request(path).header("Authorization", "Bearer customer-token").GET().build();
            var response = client.send(get, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());
            assertEquals("GET " + path + " Bearer customer-token null ", response.body());
        }
    }

    @Test
    void forwardsBearerQueryAndEtagWithoutSpoofedHeaders() throws Exception {
        var response = send("GET", "/api/vehicles?q=car&page=1", "CUSTOMER");
        assertEquals(200, response.statusCode());
        assertEquals("GET /api/vehicles?q=car&page=1 Bearer CUSTOMER test-id ", response.body());
        assertEquals("\"1\"", response.headers().firstValue("ETag").orElseThrow());
    }

    @Test
    void preservesOwnershipDenialAndRejectsStaffProfiles() throws Exception {
        assertEquals(200, send("GET", "/api/users/1", "CUSTOMER").statusCode());
        assertEquals(403, send("GET", "/api/users/2", "CUSTOMER").statusCode());
        assertEquals(200, send("PUT", "/api/users/1", "ADMIN").statusCode());
        assertEquals(403, send("GET", "/api/users/1", "STAFF").statusCode());
    }

    @Test
    void notificationRoutes() throws Exception {
        String path = "/api/notifications";
        assertEquals(401, send("GET", path, null).statusCode());
        assertEquals(401, send("PUT", path + "/1/read", null).statusCode());
        for (String role : List.of("CUSTOMER", "STAFF", "ADMIN")) {
            assertEquals(200, send("GET", path + "?unread=true&page=0&size=10", role).statusCode());
            assertEquals(200, send("PUT", path + "/1/read", role).statusCode());
        }
        assertEquals(403, send("GET", path + "/1", "ADMIN").statusCode());
        assertEquals(403, send("POST", path, "ADMIN").statusCode());
        assertEquals(403, send("PUT", path + "/all/read", "ADMIN").statusCode());
    }

    @Test
    void paymentRoutes() throws Exception {
        assertEquals(401, send("POST", "/api/payments", null).statusCode());
        assertEquals(200, send("POST", "/api/payments", "CUSTOMER").statusCode());
        assertEquals(403, send("POST", "/api/payments", "ADMIN").statusCode());
        assertEquals(403, send("GET", "/api/payments/1", "STAFF").statusCode());
        assertEquals(200, send("GET", "/api/payments/1", "CUSTOMER").statusCode());
        assertEquals(200, send("GET", "/api/payments/1/invoice", "ADMIN").statusCode());
        assertEquals(403, send("POST", "/api/payments/1/refund", "ADMIN").statusCode());
    }

    @Test
    void privateFeedbackAndAdminReports() throws Exception {
        String feedback = "/api/bookings/6/feedback";
        String summary = "/api/bookings/reports/summary?from=2026-12-01&to=2027-01-01";
        assertEquals(401, send("POST", feedback, null).statusCode());
        assertEquals(401, send("GET", summary, null).statusCode());
        for (String role : List.of("CUSTOMER", "ADMIN", "STAFF")) {
            assertEquals(role.equals("CUSTOMER") ? 200 : 403, send("POST", feedback, role).statusCode());
            assertEquals(role.equals("ADMIN") ? 200 : 403, send("GET", summary, role).statusCode());
        }
    }

    @Test
    void handoverRoutes() throws Exception {
        for (String path : List.of("/api/bookings/1/pickup", "/api/bookings/1/return")) {
            assertEquals(401, send("PUT", path, null).statusCode());
            assertEquals(403, send("PUT", path, "CUSTOMER").statusCode());
            assertEquals(200, send("PUT", path, "STAFF").statusCode());
            assertEquals(200, send("PUT", path, "ADMIN").statusCode());
        }
    }

    @Test
    void bookingRoutes() throws Exception {
        assertEquals(401, send("GET", "/api/bookings/1", null).statusCode());
        assertEquals(200, send("POST", "/api/bookings/quote", "CUSTOMER").statusCode());
        assertEquals(200, send("POST", "/api/bookings", "CUSTOMER").statusCode());
        assertEquals(403, send("POST", "/api/bookings", "ADMIN").statusCode());
        assertEquals(200, send("GET", "/api/bookings/customer/1", "CUSTOMER").statusCode());
        assertEquals(403, send("GET", "/api/bookings", "CUSTOMER").statusCode());
        assertEquals(200, send("GET", "/api/bookings", "STAFF").statusCode());
        assertEquals(200, send("GET", "/api/bookings/1", "STAFF").statusCode());
        assertEquals(403, send("PUT", "/api/bookings/1/cancel", "STAFF").statusCode());
        assertEquals(200, send("PUT", "/api/bookings/1/cancel", "ADMIN").statusCode());
    }

    @Test
    void fleetPermissions() throws Exception {
        for (String role : List.of("CUSTOMER", "STAFF", "ADMIN")) {
            assertEquals(200, send("GET", "/api/vehicles", role).statusCode());
            assertEquals(200, send("GET", "/api/vehicles/1", role).statusCode());
            int writeStatus = role.equals("ADMIN") ? 200 : 403;
            assertEquals(writeStatus, send("POST", "/api/vehicles", role).statusCode());
            assertEquals(writeStatus, send("PUT", "/api/vehicles/1", role).statusCode());
            assertEquals(writeStatus, send("DELETE", "/api/vehicles/1", role).statusCode());
            assertEquals(role.equals("CUSTOMER") ? 403 : 200, send("PUT", "/api/vehicles/1/status", role).statusCode());
        }

    }

    @Test
    void missingInvalidAndExpiredTokens() throws Exception {
        assertEquals(401, send("GET", "/api/vehicles", null).statusCode());
        assertEquals(401, send("GET", "/api/users/1", "invalid").statusCode());
        assertEquals(401, send("GET", "/api/vehicles/1", "expired").statusCode());
    }

    @Test
    void checksClaims() {
        var validator = SecurityConfig.validator("test");
        Jwt valid = token("CUSTOMER", 300);
        assertFalse(validator.validate(valid).hasErrors());
        assertTrue(validator.validate(token("CUSTOMER", -1)).hasErrors());
        assertTrue(validator.validate(token("ROOT", 300)).hasErrors());
        assertTrue(validator.validate(Jwt.withTokenValue("test").headers(h -> h.putAll(valid.getHeaders()))
            .claims(c -> c.putAll(valid.getClaims())).issuer("other").build()).hasErrors());
        assertTrue(validator.validate(Jwt.withTokenValue("test").headers(h -> h.putAll(valid.getHeaders()))
            .claims(c -> c.putAll(valid.getClaims())).audience(List.of("other")).build()).hasErrors());
    }

    @Test
    void deniesInternalAndUnpublishedRoutes() throws Exception {
        for (String path : List.of("/internal/accounts/1/access", "/auth-service/internal/accounts/1/access",
                "/actuator/env", "/api/bookings/1/pickup", "/internal/availability", "/api/auth/accounts")) {
            assertEquals(403, send("GET", path, "ADMIN").statusCode());
        }
    }

    @Test
    void unavailableService() throws Exception {
        var instances = discovery.getInstances("vehicle-service");
        var vehicles = List.copyOf(instances);
        instances.clear();
        try {
            assertEquals(503, send("GET", "/api/vehicles", "CUSTOMER").statusCode());
        } finally {
            instances.addAll(vehicles);
        }
    }

    @Test
    void recentlyStoppedInstance() throws Exception {
        var instance = discovery.getInstances("vehicle-service").getFirst();
        var original = instance.getUri();
        var stopped = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stopped.start();
        instance.setUri(URI.create("http://127.0.0.1:" + stopped.getAddress().getPort()));
        stopped.stop(0);
        try {
            assertEquals(503, send("GET", "/api/vehicles", "CUSTOMER").statusCode());
        } finally {
            instance.setUri(original);
        }
    }

    @Test
    void corsPreflight() throws Exception {
        var builder = request("/api/users/1").method("OPTIONS", HttpRequest.BodyPublishers.noBody())
            .header("Access-Control-Request-Method", "PUT").header("Access-Control-Request-Headers", "Authorization");
        String origin = "http://localhost:5173";
        var accepted = client.send(builder.setHeader("Origin", origin).build(), HttpResponse.BodyHandlers.discarding());
        assertEquals(200, accepted.statusCode());
        assertEquals(origin, accepted.headers().firstValue("Access-Control-Allow-Origin").orElseThrow());
        var denied = builder.setHeader("Origin", "https://other.example").build();
        assertEquals(403, client.send(denied, HttpResponse.BodyHandlers.discarding()).statusCode());
    }
}
