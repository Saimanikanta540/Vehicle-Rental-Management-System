package com.wtn.vehicle;

import java.net.URI;
import java.net.http.*;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "VEHICLE_TEST_DB", matches = "vehicle_db_test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.kafka.listener.auto-startup=false",
    "eureka.client.enabled=false",
    "spring.datasource.url=jdbc:mysql://${DB_HOST:127.0.0.1}:${DB_PORT:3306}/vehicle_db_test"})
@ActiveProfiles("local")
class VehicleIntegrationTest {
    @LocalServerPort int port;
    @Autowired com.wtn.vehicle.service.VehicleReturnConsumer returns;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    final HttpClient client = HttpClient.newHttpClient();
    final String registration = "AP" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    final String input = """
        {"vehicleName":"Hyundai Creta","vehicleType":"SUV","registrationNumber":"%s",
        "pricePerDay":"2500.00","availabilityStatus":"AVAILABLE"}
        """.formatted(registration).strip();

    private JsonNode call(String method, String path, String body, int expected, String... headers) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/vehicles" + path))
            .header("Content-Type", "application/json")
            .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (headers.length > 0) request.headers(headers);
        var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(expected, response.statusCode(), response.body());
        if (expected == 201) {
            assertTrue(response.headers().firstValue("Location").orElseThrow().startsWith("/api/vehicles/"));
            assertEquals("\"0\"", response.headers().firstValue("ETag").orElseThrow());
        }
        return expected == 204 ? null : json.readTree(response.body());
    }

    private String create() throws Exception {
        return "/" + call("POST", "", input, 201, "Idempotency-Key", UUID.randomUUID().toString())
            .get("vehicleId").asString();
    }

    @Test
    void createReplayAndDuplicate() throws Exception {
        String key = UUID.randomUUID().toString();
        var result = call("POST", "", input, 201, "Idempotency-Key", key);
        assertEquals("2500.00", result.get("pricePerDay").asString());
        assertEquals(result, call("POST", "", input, 201, "Idempotency-Key", key));
        call("POST", "", input.replace("Creta", "Other"), 409, "Idempotency-Key", key);
        call("POST", "", input.replace(registration, registration.toUpperCase()), 409,
            "Idempotency-Key", UUID.randomUUID().toString());
    }

    @Test
    void concurrentRegistrationsHaveOneWinner() throws Exception {
        var gate = new java.util.concurrent.CyclicBarrier(2);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Integer> submit = () -> {
                var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/vehicles"))
                    .header("Content-Type", "application/json")
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .POST(HttpRequest.BodyPublishers.ofString(input)).build();
                gate.await(5, java.util.concurrent.TimeUnit.SECONDS);
                return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            };
            var first = pool.submit(submit);
            var second = pool.submit(submit);
            assertEquals(java.util.List.of(201, 409),
                java.util.stream.Stream.of(first.get(), second.get()).sorted().toList());
        }
    }

    @Test
    void validationAndMissingResource() throws Exception {
        for (String bad : new String[]{input.replace("2500.00", "-1"), input.replace("SUV", " "),
                input.replace("2500.00", "1.001"), input.replace("AVAILABLE", "UNKNOWN"),
                input.replace("vehicleName", "other")}) {
            assertTrue(call("POST", "", bad, 400, "Idempotency-Key", UUID.randomUUID().toString())
                .has("correlationId"));
        }
        call("POST", "", input, 400);
        call("GET", "/9223372036854775807", "", 404);
        call("GET", "?size=101", "", 400);
        call("GET", "?pickupDate=2027-12-10", "", 400);
    }

    @Test
    void readEditChangeStatusAndRetire() throws Exception {
        String path = create();
        assertEquals("Hyundai Creta", call("GET", path, "", 200).get("vehicleName").asString());
        String edit = input.replace("2500", "3000").replace("}", ",\"version\":0}");
        assertEquals(1, call("PUT", path, edit, 200).get("version").asInt());
        call("PUT", path, edit, 409);
        String change = "{\"availabilityStatus\":\"MAINTENANCE\",\"version\":1}";
        String key = UUID.randomUUID().toString();
        var updated = call("PUT", path + "/status", change, 200, "Idempotency-Key", key);
        assertEquals(updated, call("PUT", path + "/status", change, 200, "Idempotency-Key", key));
        call("DELETE", path, "", 412, "If-Match", "\"0\"");
        call("DELETE", path, "", 204, "If-Match", "\"2\"");
        assertEquals("RETIRED", call("GET", path, "", 200).get("availabilityStatus").asString());
        call("PUT", path, edit.replace(":0}", ":3}"), 409);
        assertEquals(0, call("GET", "?q=" + registration, "", 200).get("total").asInt());
    }

    @Test
    void searchPriceTypeAndPagination() throws Exception {
        create();
        String query = "?q=" + registration + "&vehicleType=suv&size=1&maxPrice=";
        assertEquals(1, call("GET", query + "2500", "", 200).get("total").asInt());
        assertEquals(0, call("GET", query + "2499", "", 200).get("total").asInt());
        assertEquals(0, call("GET", query + "2500&page=1", "", 200).get("items").size());
        assertEquals(0, call("GET", query + "2500&availabilityStatus=MAINTENANCE", "", 200).get("total").asInt());
    }

    @Test
    void mysqlEnforcesConstraintsWithoutController() throws Exception {
        create();
        String sql = """
            INSERT INTO vehicles(vehicle_name,vehicle_type,registration_number,price_per_day,availability_status)
            VALUES ('Car','SUV',?,?,?)
            """;
        assertThrows(DataIntegrityViolationException.class,
            () -> jdbc.update(sql, registration.toUpperCase(), 12, "AVAILABLE"));
        assertThrows(org.springframework.dao.DataAccessException.class,
            () -> jdbc.update(sql, registration + "X", 0, "AVAILABLE"));
        assertThrows(org.springframework.dao.DataAccessException.class,
            () -> jdbc.update(sql, registration + "Y", 12, "RETIRED"));
    }

    @Test void replayAndOlderReturnsCannotReopenRetiredVehicle() throws Exception {
        String path = create();
        String vehicle = path.substring(1);
        call("DELETE",path,"",204,"If-Match","\"0\"");
        var recent = returned(vehicle,"72","2026-12-18T10:00:00Z");
        returns.receive(recent);
        returns.receive(recent);
        returns.receive(returned(vehicle,"71","2026-12-17T10:00:00Z"));
        assertEquals(72L,jdbc.queryForObject("SELECT booking_id FROM last_returns WHERE vehicle_id=?",Long.class,vehicle));
        assertEquals("RETIRED",jdbc.queryForObject("SELECT availability_status FROM vehicles WHERE vehicle_id=?",String.class,vehicle));
    }

    private org.apache.kafka.clients.consumer.ConsumerRecord<String,String> returned(String vehicle,String booking,String time) {
        var event = """
            {"eventId":"%s","eventType":"VehicleReturned","producer":"booking-service","schemaVersion":1,
             "correlationId":"%s","aggregateId":"%s","aggregateVersion":3,"occurredAt":"%s",
             "data":{"bookingId":"%s","customerId":"7","vehicleId":"%s","returnedAt":"%s"}}
            """.formatted(UUID.randomUUID(),UUID.randomUUID(),booking,time,booking,vehicle,time);
        return new org.apache.kafka.clients.consumer.ConsumerRecord<>("test-phase53-events",0,0,booking,event);
    }
}
