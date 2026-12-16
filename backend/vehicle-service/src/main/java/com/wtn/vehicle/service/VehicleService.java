package com.wtn.vehicle.service;

import com.wtn.vehicle.dto.VehicleDtos.*;
import com.wtn.vehicle.dto.VehicleMapper;
import com.wtn.vehicle.entity.*;
import com.wtn.vehicle.exception.ApiFailure;
import com.wtn.vehicle.repository.VehicleRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Pageable;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
public class VehicleService {
    private final VehicleRepository vehicles;
    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    private final FleetCoordinator fleet;

    public VehicleService(FleetCoordinator fleet, VehicleRepository vehicles, JdbcTemplate jdbc, JsonMapper json) {
        this.fleet = fleet;
        this.vehicles = vehicles;
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional
    public View create(Create input, UUID key) {
        return once("create", key, input, 201, () -> save(new Vehicle(), input));
    }

    @Transactional(readOnly = true)
    public Results list(String q, String type, BigDecimal max, VehicleStatus status, int page, int size) {
        var result = vehicles.search(q.strip(), type == null ? null : type.strip(), max, status,
            PageRequest.of(page, size, Sort.by("vehicleId")));
        return new Results(result.map(VehicleMapper::view).getContent(), page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public View get(long id) {
        return VehicleMapper.view(find(id));
    }

    public Results datedList(String q, String type, BigDecimal max, VehicleStatus status, int page, int size,
                             LocalDate pickup, LocalDate end) {
        var candidates = vehicles.search(q.strip(), type == null ? null : type.strip(), max, status,
            Pageable.unpaged(Sort.by("vehicleId"))).getContent();
        if (status != VehicleStatus.AVAILABLE) return new Results(List.of(), page, size, 0);
        var conflicts = fleet.unavailable(candidates.stream().map(Vehicle::getVehicleId).toList(), pickup, end);
        var free = candidates.stream().filter(v -> !conflicts.contains(v.getVehicleId())).toList();
        var items = free.stream().skip((long) page * size).limit(size).map(v -> VehicleMapper.view(v).dated(true)).toList();
        return new Results(items, page, size, free.size());
    }

    public View datedGet(long id, LocalDate pickup, LocalDate end) {
        var view = get(id);
        return view.dated(view.availabilityStatus() == VehicleStatus.AVAILABLE
            && !fleet.unavailable(List.of(id), pickup, end).contains(id));
    }

    public Finish outcome(UUID token) { return fleet.outcome(token); }

    public View update(long id, Update input) {
        editable(id, input.version());
        ensureOperational(input.availabilityStatus());
        return fleet.change(id, input.version(), input.availabilityStatus() != VehicleStatus.AVAILABLE,
            () -> save(editable(id, input.version()), input));
    }

    public View changeStatus(long id, StatusChange input, UUID key) {
        String operation = "status/" + id;
        var previous = replay(operation, key, input);
        if (previous != null) return previous;
        ensureOperational(input.availabilityStatus());
        editable(id, input.version());
        return fleet.change(id, input.version(), input.availabilityStatus() != VehicleStatus.AVAILABLE,
            () -> once(operation, key, input, 200, () -> {
                Vehicle vehicle = editable(id, input.version());
                vehicle.changeStatus(input.availabilityStatus());
                vehicles.flush();
                return VehicleMapper.view(vehicle);
            }));
    }

    public void retire(long id, String etag) {
        Vehicle vehicle = find(id);
        if (!etag.equals("\"" + vehicle.getVersion() + "\"")) {
            throw new ApiFailure(412, "PRECONDITION_FAILED", "Supply the current quoted ETag");
        }
        if (vehicle.getAvailabilityStatus() != VehicleStatus.RETIRED) {
            fleet.change(id, vehicle.getVersion(), true, () -> {
                Vehicle current = editable(id, vehicle.getVersion());
                current.retire();
                vehicles.flush();
                return VehicleMapper.view(current);
            });
        }
    }

    private Vehicle find(long id) {
        return vehicles.findById(id).orElseThrow(() -> new ApiFailure(404, "NOT_FOUND", "Vehicle not found"));
    }

    private Vehicle editable(long id, long version) {
        Vehicle vehicle = find(id);
        if (vehicle.getVersion() != version || vehicle.getAvailabilityStatus() == VehicleStatus.RETIRED) {
            throw new ApiFailure(409, "NOT_EDITABLE", "Stale version or retired vehicle");
        }
        return vehicle;
    }

    private void ensureOperational(VehicleStatus status) {
        if (status == VehicleStatus.RETIRED) {
            throw new ApiFailure(409, "USE_DELETE", "Use DELETE to retire a vehicle");
        }
    }

    private View save(Vehicle vehicle, Details input) {
        ensureOperational(input.availabilityStatus());
        VehicleMapper.apply(input, vehicle);
        return VehicleMapper.view(vehicles.saveAndFlush(vehicle));
    }

    private String actor() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication instanceof JwtAuthenticationToken ? authentication.getName() : "local";
    }

    private String digest(Object input) {
        String digest;
        try {
            digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(json.writeValueAsBytes(input)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
        return digest;
    }

    private View replay(String operation, UUID key, Object input) {
        var previous = jdbc.query("""
            SELECT body_digest, response_body FROM request_keys
            WHERE actor=? AND operation=? AND request_key=?
            """, (rs, row) -> {
                if (!digest(input).equals(rs.getString(1))) {
                    throw new ApiFailure(409, "KEY_REUSED", "Key already used with different input");
                }
                return json.readValue(rs.getString(2), View.class);
            }, actor(), operation, key.toString());
        return previous.isEmpty() ? null : previous.getFirst();
    }

    private View once(String operation, UUID key, Object input, int status, Supplier<View> write) {
        var previous = replay(operation, key, input);
        if (previous != null) return previous;

        View result = write.get();
        jdbc.update("""
            INSERT INTO request_keys(actor, operation, request_key, body_digest, resource_id, result_status, response_body)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """, actor(), operation, key.toString(), digest(input), result.vehicleId(), status, json.writeValueAsString(result));
        return result;
    }
}
