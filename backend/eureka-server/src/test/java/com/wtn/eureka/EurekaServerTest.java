package com.wtn.eureka;

import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EurekaServerTest {
    @Test
    void dashboardAndStandaloneRegistryAreAvailable(@LocalServerPort int port) throws Exception {
        var client = HttpClient.newHttpClient();
        String url = "http://127.0.0.1:" + port;
        var page = client.send(HttpRequest.newBuilder(URI.create(url + "/")).build(),
            HttpResponse.BodyHandlers.ofString());
        assertEquals(200, page.statusCode());
        assertTrue(page.body().contains("Instances currently registered"));
        var registry = client.send(HttpRequest.newBuilder(URI.create(url + "/eureka/apps"))
            .header("Accept", "application/json").build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, registry.statusCode());
        assertTrue(registry.body().contains("applications"));
        assertFalse(registry.body().contains("EUREKA-SERVER"));
    }
}
