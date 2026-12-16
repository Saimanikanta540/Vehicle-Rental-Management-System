package com.wtn.booking.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.wtn.booking.dto.BookingDtos.Finish;
import com.wtn.booking.exception.ApiFailure;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalancerInterceptor;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;

@Component
public class RentalClient {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Vehicle(String vehicleId, BigDecimal pricePerDay, String currency,
                          String availabilityStatus, Long version) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Profile(String userId) {}

    private final RestClient client;
    private final String key;

    public RentalClient(LoadBalancerInterceptor balancer, @Value("${services.internal-key}") String key) {
        this.key = key;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        client = RestClient.builder().requestFactory(factory).requestInterceptor(balancer).build();
    }

    public void customer(Jwt jwt) {
        try {
            var response = client.get().uri("http://user-service/api/users/{id}", jwt.getSubject())
                .headers(h -> h.setBearerAuth(jwt.getTokenValue())).retrieve().toEntity(Profile.class);
            if (response.getStatusCode().value() != 200 || response.getBody() == null
                    || !jwt.getSubject().equals(response.getBody().userId())) {
                throw new ApiFailure(409, "PROFILE_REQUIRED", "A completed customer profile is required");
            }
        } catch (HttpClientErrorException ex) {
            int status = ex.getStatusCode().value();
            throw new ApiFailure(status == 404 ? 409 : status, "CUSTOMER_INVALID", "Customer validation failed");
        } catch (RestClientException | IllegalStateException ex) {
            throw unavailable();
        }
    }

    public Vehicle vehicle(long id) {
        try {
            var vehicle = client.get().uri("http://vehicle-service/internal/vehicles/{id}", id)
                .header("X-Profile-Key", key).retrieve().body(Vehicle.class);
            if (vehicle == null || !Long.toString(id).equals(vehicle.vehicleId()) || vehicle.version() == null
                    || vehicle.pricePerDay() == null || vehicle.pricePerDay().signum() <= 0
                    || !"INR".equals(vehicle.currency())) throw unavailable();
            return vehicle;
        } catch (HttpClientErrorException.NotFound missing) {
            throw new ApiFailure(404, "NO_VEHICLE", "Vehicle not found");
        } catch (RestClientException | IllegalStateException ex) {
            throw unavailable();
        }
    }

    Finish outcome(String operation) {
        try {
            return client.get().uri("http://vehicle-service/internal/changes/{id}", operation)
                .header("X-Profile-Key", key).retrieve().body(Finish.class);
        } catch (RestClientException | IllegalStateException ex) {
            throw unavailable();
        }
    }

    private ApiFailure unavailable() {
        return new ApiFailure(503, "UNAVAILABLE", "Required service unavailable");
    }
}
