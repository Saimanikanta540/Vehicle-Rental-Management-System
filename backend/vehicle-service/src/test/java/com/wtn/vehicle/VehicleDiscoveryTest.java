package com.wtn.vehicle;

import java.net.URI;
import java.net.http.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import com.wtn.vehicle.dto.VehicleDtos.Results;
import com.wtn.vehicle.dto.VehicleDtos.View;
import com.wtn.vehicle.entity.VehicleStatus;
import org.springframework.security.oauth2.jwt.*;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import org.awaitility.Awaitility;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.core.env.Environment;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;

import com.wtn.vehicle.service.VehicleService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.kafka.listener.auto-startup=false",
    "eureka.client.enabled=${test.eureka:false}",
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration"})
class VehicleDiscoveryTest {
    @MockitoBean org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Test
    void registrationSettings(@Autowired Environment env, @Autowired DiscoveryClient discovery,
                              @LocalServerPort int localPort) {
        String name = "vehicle-service";
        assertEquals(name, env.getProperty("spring.application.name"));
        assertEquals("127.0.0.1", env.getProperty("eureka.instance.hostname"));
        // The optional live check targets only a separate test registry.
        if (env.getProperty("eureka.client.enabled", Boolean.class, false)) {
            Awaitility.await().atMost(Duration.ofSeconds(60)).until(() ->
                discovery.getInstances(name).stream().anyMatch(instance ->
                    instance.getPort() == localPort && instance.getHost().equals("127.0.0.1")));
        }
    }

    @MockitoBean VehicleService service;
    @MockitoBean com.wtn.vehicle.service.FleetCoordinator fleet;
    @MockitoBean JwtDecoder decoder;

    @Test
    void customerCanBrowseWithOnlyAnAuthServiceBearerToken(@LocalServerPort int port) throws Exception {
        Instant issued = Instant.now().minusSeconds(1);
        var jwt = Jwt.withTokenValue("customer-token").header("alg", "RS256").header("kid", "test")
            .issuer("auth-service").audience(List.of("vehicle-rental")).subject("42")
            .claim("role", "CUSTOMER").claim("jti", UUID.randomUUID().toString())
            .issuedAt(issued).expiresAt(issued.plusSeconds(900)).build();
        assertFalse(SecurityConfig.validator("test").validate(jwt).hasErrors());
        when(decoder.decode(jwt.getTokenValue())).thenReturn(jwt);
        var vehicle = new View("1", "Creta", "SUV", "AP123", "2500.00", "INR", VehicleStatus.AVAILABLE, 0);
        when(service.list("", null, null, VehicleStatus.AVAILABLE, 0, 20))
            .thenReturn(new Results(List.of(vehicle), 0, 20, 1));
        when(service.get(1)).thenReturn(vehicle);

        var client = HttpClient.newHttpClient();
        for (String path : List.of("/api/vehicles", "/api/vehicles/1")) {
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Authorization", "Bearer " + jwt.getTokenValue()).GET().build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());
            assertTrue(response.body().contains("Creta"));
        }
    }

    @Test
    void directVehicleAccessChecksRoles(@LocalServerPort int port) throws Exception {
        var client = HttpClient.newHttpClient();
        String url = "http://127.0.0.1:" + port + "/api/vehicles";
        var request = HttpRequest.newBuilder(URI.create(url)).header("X-Role", "ADMIN");
        var discard = HttpResponse.BodyHandlers.discarding();
        assertEquals(401, client.send(request.build(), discard).statusCode());
        when(decoder.decode("bad")).thenThrow(new BadJwtException("bad"));
        assertEquals(401, client.send(request.setHeader("Authorization", "Bearer bad").build(), discard).statusCode());

        for (String role : List.of("CUSTOMER", "STAFF", "ADMIN")) {
            Instant now = Instant.now();
            var token = Jwt.withTokenValue(role).header("kid", "test").subject("1").claim("jti", "test")
                .claim("role", role).issuer("auth-service").audience(List.of("vehicle-rental"))
                .issuedAt(now.minusSeconds(30)).expiresAt(now.plusSeconds(60)).build();
            assertFalse(SecurityConfig.validator("test").validate(token).hasErrors());
            assertTrue(SecurityConfig.validator("wrong").validate(token).hasErrors());
            when(decoder.decode(role)).thenReturn(token);
            request.setHeader("Authorization", "Bearer " + role);
            assertEquals(200, client.send(request.uri(URI.create(url)).GET().build(), discard).statusCode());
            int writeStatus = role.equals("ADMIN") ? 400 : 403;
            assertEquals(writeStatus, client.send(request.POST(HttpRequest.BodyPublishers.noBody()).build(), discard).statusCode());
            var edit = request.uri(URI.create(url + "/1")).PUT(HttpRequest.BodyPublishers.noBody());
            assertEquals(writeStatus, client.send(edit.build(), discard).statusCode());
            var delete = request.uri(URI.create(url + "/1")).setHeader("If-Match", "\"0\"").DELETE();
            assertEquals(role.equals("ADMIN") ? 204 : 403, client.send(delete.build(), discard).statusCode());
            // An authorized caller reaches MVC validation of the missing request body.
            var status = request.uri(URI.create(url + "/1/status")).PUT(HttpRequest.BodyPublishers.noBody());
            assertEquals(role.equals("CUSTOMER") ? 403 : 400, client.send(status.build(), discard).statusCode());
        }
    }
}
