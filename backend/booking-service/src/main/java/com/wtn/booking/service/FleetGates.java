package com.wtn.booking.service;

import com.wtn.booking.dto.BookingDtos.*;
import com.wtn.booking.exception.ApiFailure;
import com.wtn.booking.repository.BookingRepository;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class FleetGates {
    private final JdbcTemplate jdbc;
    private final BookingRepository bookings;
    private final TransactionTemplate tx;
    private final RentalClient client;

    public FleetGates(JdbcTemplate jdbc, BookingRepository bookings, TransactionTemplate tx, RentalClient client) {
        this.jdbc = jdbc;
        this.bookings = bookings;
        this.tx = tx;
        this.client = client;
    }

    private record Row(long version, String token, boolean blocked) {}

    private Row lock(long id, long version) {
        jdbc.update("""
            INSERT INTO vehicle_gates(vehicle_id, fleet_version) VALUES (?, ?)
            ON DUPLICATE KEY UPDATE vehicle_id=vehicle_id
            """, id, version);
        return jdbc.queryForObject("""
            SELECT fleet_version, freeze_token, blocked FROM vehicle_gates WHERE vehicle_id=? FOR UPDATE
            """, (rs, n) -> new Row(rs.getLong(1), rs.getString(2), rs.getBoolean(3)), id);
    }

    void lockExisting(long id) {
        if (jdbc.queryForList("SELECT vehicle_id FROM vehicle_gates WHERE vehicle_id=? FOR UPDATE", Long.class, id).isEmpty()) {
            throw conflict();
        }
    }

    void allocate(long id, long version) {
        Row gate = lock(id, version);
        if (gate.version != version || gate.token != null || gate.blocked) throw conflict();
    }

    List<Long> unavailable(Availability query) {
        var ids = query.vehicleIds();
        var blocked = jdbc.queryForList("SELECT vehicle_id FROM vehicle_gates WHERE (blocked OR freeze_token IS NOT NULL)"
            + " AND vehicle_id IN (" + String.join(",", Collections.nCopies(ids.size(), "?")) + ")",
            Long.class, ids.toArray());
        var result = new HashSet<>(blocked);
        result.addAll(bookings.conflicts(ids, query.pickupDate(), query.returnDate()));
        return List.copyOf(result);
    }

    @Transactional
    public Gate freeze(long id, Freeze change) {
        Row gate = lock(id, change.expectedVersion());
        String token = change.operationId().toString();
        var prior = jdbc.queryForList("SELECT state FROM gate_operations WHERE operation_id=? AND vehicle_id=?"
            + " AND expected_version=? AND blocked=?", String.class, token, id, change.expectedVersion(), change.blocked());
        if (!prior.isEmpty()) return new Gate(change.operationId(), prior.getFirst());
        if (gate.token != null || gate.version != change.expectedVersion()
                || (change.blocked() && bookings.active(id) > 0)) throw conflict();
        jdbc.update("UPDATE vehicle_gates SET freeze_token=? WHERE vehicle_id=?", token, id);
        jdbc.update("""
            INSERT INTO gate_operations(operation_id,vehicle_id,expected_version,state,blocked,updated_at)
            VALUES (?,?,?,'FROZEN',?,UTC_TIMESTAMP(6))
            """, token, id, change.expectedVersion(), change.blocked());
        return new Gate(change.operationId(), "FROZEN");
    }

    @Transactional
    public Gate finish(long id, Finish change) {
        lockExisting(id);
        String token = change.token().toString();
        var states = jdbc.queryForList("SELECT state FROM gate_operations WHERE operation_id=? AND vehicle_id=?",
            String.class, token, id);
        if (states.isEmpty()) throw conflict();
        if (!states.getFirst().equals("FROZEN")) return new Gate(change.token(), states.getFirst());
        int updated;
        if (change.committed()) {
            updated = jdbc.update("""
                UPDATE vehicle_gates SET fleet_version=?, blocked=?, freeze_token=NULL
                WHERE vehicle_id=? AND freeze_token=? AND fleet_version <= ?
                """, change.resultingVersion(), change.blocked(), id, token, change.resultingVersion());
        } else {
            updated = jdbc.update("UPDATE vehicle_gates SET freeze_token=NULL WHERE vehicle_id=? AND freeze_token=?", id, token);
        }
        if (updated != 1) throw conflict();
        String state = change.committed() ? "COMMITTED" : "ABORTED";
        jdbc.update("UPDATE gate_operations SET state=?, resulting_version=?, updated_at=UTC_TIMESTAMP(6) WHERE operation_id=?",
            state, change.resultingVersion(), token);
        return new Gate(change.token(), state);
    }

    @Scheduled(fixedDelay = 30000)
    public void recover() {
        var pending = jdbc.queryForList("""
            SELECT operation_id, vehicle_id FROM gate_operations WHERE state='FROZEN'
            AND updated_at < UTC_TIMESTAMP(6) - INTERVAL 30 SECOND
            """);
        for (var row : pending) {
            String token = (String) row.get("operation_id");
            try {
                Finish outcome = client.outcome(token);
                if (outcome != null && token.equals(outcome.token().toString())) {
                    tx.executeWithoutResult(s -> finish(((Number) row.get("vehicle_id")).longValue(), outcome));
                }
            } catch (ApiFailure unavailable) {
                // Keep the gate frozen until the vehicle owner reports a durable outcome.
            }
        }
    }

    private ApiFailure conflict() {
        return new ApiFailure(409, "FLEET_CONFLICT", "Vehicle changed, has active rentals or is being edited");
    }
}
