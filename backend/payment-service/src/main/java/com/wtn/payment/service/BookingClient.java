package com.wtn.payment.service;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.wtn.payment.exception.ApiFailure;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalancerInterceptor;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;

@Component
public class BookingClient {
    @JsonIgnoreProperties(ignoreUnknown=true)
    public record Snapshot(String bookingId, String customerId, String bookingStatus, BigDecimal totalAmount,
                           String currency, String paymentId, Instant expiresAt) {}

    private final RestClient client;
    private final String key;

    public BookingClient(LoadBalancerInterceptor balancer, @Value("${services.internal-key}") String key) {
        this.key = key;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        client = RestClient.builder().requestFactory(factory).requestInterceptor(balancer).build();
    }

    public Snapshot get(long id) {
        try {
            var b = client.get().uri("http://booking-service/internal/bookings/{id}", id)
                .header("X-Profile-Key", key).retrieve().body(Snapshot.class);
            if (b != null && Long.toString(id).equals(b.bookingId()) && b.customerId() != null
                    && b.bookingStatus() != null && b.totalAmount() != null && b.totalAmount().signum() > 0
                    && b.totalAmount().scale() == 2 && b.totalAmount().precision() <= 10
                    && "INR".equals(b.currency()) && b.expiresAt() != null) return b;
        } catch (HttpClientErrorException.NotFound missing) {
            throw new ApiFailure(404, "NOT_FOUND", "Booking not found");
        } catch (RestClientException | IllegalStateException ex) {
            throw unavailable();
        }
        throw unavailable();
    }

    private ApiFailure unavailable() {
        return new ApiFailure(503, "UNAVAILABLE", "Required service unavailable");
    }
}
