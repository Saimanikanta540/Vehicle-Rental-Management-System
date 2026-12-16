package com.wtn.vehicle.service;

import com.wtn.vehicle.dto.VehicleDtos.*;
import com.wtn.vehicle.dto.VehicleMapper;
import com.wtn.vehicle.entity.*;
import com.wtn.vehicle.exception.ApiFailure;
import com.wtn.vehicle.repository.VehicleRepository;
import java.math.BigDecimal;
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
@Transactional
public class VehicleService {
    private final VehicleRepository vehicles;
    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    public VehicleService(VehicleRepository vehicles, JdbcTemplate jdbc, JsonMapper json) {
        this.vehicles = vehicles;
        this.jdbc = jdbc;
        this.json = json;
    }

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

    public View update(long id, Update input) {
        return save(editable(id, input.version()), input);
    }

    public View changeStatus(long id, StatusChange input, UUID key) {
        return once("status/" + id, key, input, 200, () -> {
            Vehicle vehicle = editable(id, input.version());
            ensureOperational(input.availabilityStatus());
            vehicle.changeStatus(input.availabilityStatus());
            vehicles.flush();
            return VehicleMapper.view(vehicle);
        });
    }

    public void retire(long id, String etag) {
        Vehicle vehicle = find(id);
        if (!etag.equals("\"" + vehicle.getVersion() + "\"")) {
            throw new ApiFailure(412, "PRECONDITION_FAILED", "Supply the current quoted ETag");
        }
        if (vehicle.getAvailabilityStatus() != VehicleStatus.RETIRED) {
            vehicle.retire();
            vehicles.flush();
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

    // Store the reply in the same transaction. A racing unique-key violation rolls back the write.
    private View once(String operation, UUID key, Object input, int status, Supplier<View> write) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        String actor = authentication instanceof JwtAuthenticationToken
            ? authentication.getName() : "local";
        String digest;
        try {
            digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(json.writeValueAsBytes(input)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
        var previous = jdbc.query("""
            SELECT body_digest, response_body FROM request_keys
            WHERE actor=? AND operation=? AND request_key=?
            """, (rs, row) -> {
                if (!digest.equals(rs.getString(1))) {
                    throw new ApiFailure(409, "KEY_REUSED", "Key already used with different input");
                }
                return json.readValue(rs.getString(2), View.class);
            }, actor, operation, key.toString());
        if (!previous.isEmpty()) return previous.getFirst();

        View result = write.get();
        jdbc.update("""
            INSERT INTO request_keys(actor, operation, request_key, body_digest, resource_id, result_status, response_body)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """, actor, operation, key.toString(), digest, result.vehicleId(), status, json.writeValueAsString(result));
        return result;
    }
}
