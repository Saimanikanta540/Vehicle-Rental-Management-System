package com.wtn.vehicle;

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
    "eureka.client.enabled=${test.eureka:false}",
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration"})
class VehicleDiscoveryTest {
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
}
