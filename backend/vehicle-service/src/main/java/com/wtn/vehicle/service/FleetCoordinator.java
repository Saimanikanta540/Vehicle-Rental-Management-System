package com.wtn.vehicle.service;

import com.wtn.vehicle.dto.VehicleDtos.*;
import com.wtn.vehicle.exception.ApiFailure;
import java.net.http.HttpClient;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalancerInterceptor;
import org.springframework.core.env.Environment;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.*;

@Service
public class FleetCoordinator {
    private record Gate(UUID token, String state) {}
    private final RestClient booking;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final boolean local;

    public FleetCoordinator(JdbcTemplate jdbc, TransactionTemplate tx, Environment env,
                            LoadBalancerInterceptor balancer, @Value("${services.internal-key}") String key) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.local = env.matchesProfiles("local");
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        booking = RestClient.builder().baseUrl("http://booking-service/internal").requestFactory(factory)
            .requestInterceptor(balancer).defaultHeader("X-Profile-Key", key).build();
    }

    public Set<Long> unavailable(List<Long> ids, LocalDate pickup, LocalDate end) {
        var conflicts = new HashSet<Long>();
        try {
            for (int i = 0; i < ids.size(); i += 500) {
                var batch = ids.subList(i, Math.min(i + 500, ids.size()));
                var result = booking.post().uri("/availability")
                    .body(Map.of("vehicleIds", batch, "pickupDate", pickup, "returnDate", end))
                    .retrieve().body(Long[].class);
                if (result == null) throw unavailable();
                Collections.addAll(conflicts, result);
            }
            return conflicts;
        } catch (RestClientException | IllegalStateException ex) {
            throw unavailable();
        }
    }

    // The remote freeze and finish calls run outside the local vehicle transaction.
    View change(long id, long version, boolean blocked, Supplier<View> write) {
        if (local) return tx.execute(s -> write.get());
        UUID token = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO fleet_changes(operation_id,vehicle_id,expected_version,state,payload,updated_at)
            VALUES (?,?,?,'PENDING',JSON_OBJECT('blocked',?),UTC_TIMESTAMP(6))
            """, token.toString(), id, version, blocked ? 1 : 0);
        try {
            var gate = booking.put().uri("/gates/{id}/freeze", id)
                .body(Map.of("operationId", token, "expectedVersion", version, "blocked", blocked))
                .retrieve().body(Gate.class);
            if (gate == null || !token.equals(gate.token()) || !"FROZEN".equals(gate.state())) throw unavailable();
            var result = tx.execute(s -> {
                int claimed = jdbc.update("""
                    UPDATE fleet_changes SET state='APPLYING' WHERE operation_id=? AND state='PENDING'
                    """, token.toString());
                if (claimed != 1) throw unavailable();
                var view = write.get();
                jdbc.update("""
                    UPDATE fleet_changes SET state='COMMITTED', resulting_version=?, updated_at=UTC_TIMESTAMP(6)
                    WHERE operation_id=?
                    """, view.version(), token.toString());
                return view;
            });
            booking.put().uri("/gates/{id}/finish", id).body(new Finish(token, true, result.version(), blocked))
                .retrieve().toBodilessEntity();
            return result;
        } catch (HttpClientErrorException.Conflict conflict) {
            throw new ApiFailure(409, "FLEET_CONFLICT", "Vehicle has live bookings or another change in progress");
        } catch (RestClientException | IllegalStateException ex) {
            throw unavailable();
        } finally {
            jdbc.update("UPDATE fleet_changes SET state='ABORTED' WHERE operation_id=? AND state='PENDING'", token.toString());
        }
    }

    // A crashed writer must lose its right to commit before the booking gate can reopen.
    @Scheduled(fixedDelay = 30000)
    public void abortAbandonedChanges() {
        jdbc.update("""
            UPDATE fleet_changes SET state='ABORTED', updated_at=UTC_TIMESTAMP(6)
            WHERE state='PENDING' AND updated_at < UTC_TIMESTAMP(6) - INTERVAL 60 SECOND
            """);
    }

    public Finish outcome(UUID token) {
        var rows = jdbc.query("""
            SELECT state, COALESCE(resulting_version,expected_version), JSON_UNQUOTE(JSON_EXTRACT(payload,'$.blocked'))
            FROM fleet_changes WHERE operation_id=? AND state IN ('COMMITTED','ABORTED')
            """, (rs, n) -> new Finish(token, "COMMITTED".equals(rs.getString(1)),
                rs.getLong(2), "1".equals(rs.getString(3))), token.toString());
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private ApiFailure unavailable() {
        return new ApiFailure(503, "BOOKING_UNAVAILABLE", "Cannot verify booking availability or fleet change");
    }
}
