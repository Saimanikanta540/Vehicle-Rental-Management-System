package com.wtn.vehicle;

import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import static org.junit.jupiter.api.Assertions.assertEquals;

@EnabledIfEnvironmentVariable(named = "VEHICLE_TEST_DB", matches = "vehicle_db_test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.kafka.listener.auto-startup=false",
    "spring.profiles.active=",
    "eureka.client.enabled=false",
    "spring.datasource.url=jdbc:mysql://${DB_HOST:127.0.0.1}:${DB_PORT:3306}/vehicle_db_test"
})
class DefaultSecurityTest {
    @Test
    void blocksReadsAndWritesOutsideLocal(@LocalServerPort int port) throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        for (String method : new String[]{"GET", "POST", "PUT", "DELETE"}) {
            String path = method.equals("GET") || method.equals("POST") ? "" : "/1";
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/vehicles" + path))
                .method(method, HttpRequest.BodyPublishers.noBody()).build();
            assertEquals(401, client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode());
        }
    }
}
