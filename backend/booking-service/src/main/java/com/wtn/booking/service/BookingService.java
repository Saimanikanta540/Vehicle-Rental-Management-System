package com.wtn.booking.service;

import com.wtn.booking.dto.BookingDtos.*;
import com.wtn.booking.entity.Booking;
import com.wtn.booking.entity.Booking.Status;
import com.wtn.booking.exception.ApiFailure;
import com.wtn.booking.repository.BookingRepository;
import java.math.BigDecimal;
import java.security.*;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.dao.PessimisticLockingFailureException;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@Service
public class BookingService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");
    private final BookingRepository bookings;
    private final FleetGates gates;
    private final RentalClient client;
    private final TransactionTemplate tx;
    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final BookingEvents events;
    private final long minutes;

    public BookingService(BookingRepository bookings, FleetGates gates, RentalClient client,
                          TransactionTemplate tx, JdbcTemplate jdbc, JsonMapper json, BookingEvents events,
                          @Value("${booking.hold-minutes}") long minutes) {
        this.bookings = bookings;
        this.gates = gates;
        this.client = client;
        this.tx = tx;
        this.jdbc = jdbc;
        this.json = json;
        this.events = events;
        if (minutes < 1) throw new IllegalArgumentException("Hold duration must be positive");
        this.minutes = minutes;
    }

    static int days(LocalDate start, LocalDate end) {
        if (start.isBefore(LocalDate.now(BUSINESS_ZONE)) || !end.isAfter(start) || end.getYear() > 9999) {
            throw new ApiFailure(422, "INVALID_INTERVAL", "Choose a current or future pickup and a later return");
        }
        return Math.toIntExact(ChronoUnit.DAYS.between(start, end));
    }

    static Quote price(Window window, RentalClient.Vehicle vehicle) {
        int days = days(window.pickupDate(), window.returnDate());
        if (!"AVAILABLE".equals(vehicle.availabilityStatus())) {
            throw new ApiFailure(409, "NOT_AVAILABLE", "Vehicle is not operationally available");
        }
        var rate = vehicle.pricePerDay().setScale(2);
        var total = rate.multiply(BigDecimal.valueOf(days));
        if (total.precision() > 10) throw new ApiFailure(422, "AMOUNT_LIMIT", "Rental exceeds amount limit");
        return new Quote(vehicle.vehicleId(), window.pickupDate(), window.returnDate(), days,
            rate.toPlainString(), "INR", total.toPlainString());
    }

    public List<Long> unavailable(Availability query) {
        days(query.pickupDate(), query.returnDate());
        return gates.unavailable(query);
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    public Quote quote(Jwt jwt, Window window) {
        days(window.pickupDate(), window.returnDate());
        client.customer(jwt);
        Quote result = price(window, client.vehicle(window.vehicleId()));
        if (!unavailable(new Availability(List.of(window.vehicleId()), window.pickupDate(), window.returnDate())).isEmpty()) {
            throw overlap();
        }
        return result;
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    public View create(Jwt jwt, UUID key, Create input) {
        var request = request(jwt, "create", key, input);
        View previous = replay(request);
        if (previous != null) return previous;
        days(input.pickupDate(), input.returnDate());
        client.customer(jwt);
        var vehicle = client.vehicle(input.vehicleId());
        Quote quote = price(input.window(), vehicle);
        if (!quote.currency().equals(input.currency()) || input.expectedDailyRate().compareTo(vehicle.pricePerDay()) != 0) {
            throw new ApiFailure(409, "PRICE_CHANGED", "Request a new quote");
        }
        return once(request, 201, () -> {
            long id = input.vehicleId();
            gates.allocate(id, vehicle.version());
            events.expireDue(id);
            if (!bookings.conflicts(List.of(id), input.pickupDate(), input.returnDate()).isEmpty()) throw overlap();
            LocalDateTime now = bookings.now();
            if (input.pickupDate().isBefore(now.atOffset(ZoneOffset.UTC).atZoneSameInstant(BUSINESS_ZONE).toLocalDate())) {
                throw new ApiFailure(422, "INVALID_INTERVAL", "Pickup is in the past");
            }
            View view = bookings.saveAndFlush(new Booking(request.actor(), quote, now, minutes)).view(now);
            events.created(view, key);
            return view;
        });
    }

    public View snapshot(long id) {
        return bookings.findById(id).orElseThrow(this::missing).view(bookings.now());
    }

    private Booking owned(Jwt jwt, long id) {
        var booking = bookings.findById(id).orElseThrow(this::missing);
        if ("CUSTOMER".equals(jwt.getClaimAsString("role"))
                && !Long.toString(booking.customerId()).equals(jwt.getSubject())) throw missing();
        return booking;
    }

    public View get(Jwt jwt, long id) {
        boolean owner = "CUSTOMER".equals(jwt.getClaimAsString("role"));
        return owned(jwt, id).view(bookings.now(), !owner, owner);
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    public Feedback feedback(Jwt jwt, long id, UUID key, FeedbackInput input) {
        var request = request(jwt, "feedback/" + id, key, input);
        return once(request, 201, () -> {
            var booking = lockBooking(id);
            if (booking.customerId() != request.actor()) throw missing();
            var now = bookings.now();
            var current = booking.view(now, false, true);
            if (current.bookingStatus() != Status.RETURNED) {
                throw new ApiFailure(409, "NOT_RETURNED", "Feedback requires a returned rental");
            }
            if (current.feedback() != null) {
                throw new ApiFailure(409, "FEEDBACK_EXISTS", "Feedback already submitted");
            }
            booking.submitFeedback(input, now);
            bookings.flush();
            return booking.view(now, false, true);
        }).feedback();
    }

    @PreAuthorize("hasRole('ADMIN')")
    public Summary summary(LocalDate from, LocalDate to) {
        if (!from.isBefore(to)) throw new ApiFailure(422, "INVALID_INTERVAL", "Invalid pickup range");
        var counts = new EnumMap<Status,Long>(Status.class);
        for (Status status : Status.values()) counts.put(status, 0L);
        // Mirror booking detail even when the expiry scheduler has not processed a hold yet.
        jdbc.query("""
            SELECT CASE WHEN booking_status='PENDING_PAYMENT' AND expires_at <= UTC_TIMESTAMP(6)
                        THEN 'EXPIRED' ELSE booking_status END AS current_status, COUNT(*)
            FROM bookings WHERE pickup_date >= ? AND pickup_date < ?
            GROUP BY current_status
            """, rs -> { counts.put(Status.valueOf(rs.getString(1)), rs.getLong(2)); }, from, to);
        return new Summary(from, to, counts.values().stream().mapToLong(Long::longValue).sum(), counts);
    }

    @PreAuthorize("hasRole('ADMIN') or (hasRole('CUSTOMER') and authentication.name == #customer.toString())")
    public Results history(Long customer, Status status, int page, int size) {
        return search(customer, null, null, null, status, PageRequest.of(page, size,
            Sort.by(Sort.Direction.DESC, "createdAt", "bookingId")));
    }

    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public Results schedule(Long vehicle, LocalDate from, LocalDate to, Status status, int page, int size) {
        if (from != null && to != null && !to.isAfter(from)) {
            throw new ApiFailure(422, "INVALID_INTERVAL", "Invalid pickup range");
        }
        return search(null, vehicle, from, to, status, PageRequest.of(page, size, Sort.by("pickupDate", "bookingId")));
    }

    private Results search(Long customer, Long vehicle, LocalDate from, LocalDate to, Status status, Pageable page) {
        var now = bookings.now();
        var result = bookings.search(customer, vehicle, from, to, status == null ? null : status.name(), now, page);
        boolean owner = customer != null && SecurityContextHolder.getContext().getAuthentication()
            .getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_CUSTOMER"));
        return new Results(result.map(b -> b.view(now, customer == null, owner)).getContent(), page.getPageNumber(), page.getPageSize(),
            result.getTotalElements());
    }

    @PreAuthorize("hasAnyRole('CUSTOMER','ADMIN')")
    public View cancel(Jwt jwt, long id, UUID key, Cancel input) {
        long vehicle = owned(jwt, id).vehicleId();
        return once(request(jwt, "cancel/" + id, key, input), 200, () -> {
            gates.lockExisting(vehicle);
            if (bookings.cancel(id, input.reason().strip()) != 1) {
                throw new ApiFailure(409, "NOT_CANCELLABLE", "Booking cannot be cancelled");
            }
            View view = get(jwt, id);
            events.cancelled(view, key, "REQUESTED");
            return view;
        });
    }

    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public View pickup(Jwt jwt, long id, UUID key, HandoverInput input) {
        var request = request(jwt, "pickup/" + id, key, input);
        View previous = replay(request);
        if (previous != null) return previous;

        // Resolve the fleet snapshot before opening the transaction, then fence changes under the gate.
        long vehicle = bookings.findById(id).orElseThrow(this::missing).vehicleId();
        var fleet = client.vehicle(vehicle);
        return once(request, 200, () -> {
            gates.allocate(vehicle, fleet.version());
            var booking = lockBooking(id);
            var now = bookings.now();
            var current = booking.view(now);
            if (current.bookingStatus() != Status.CONFIRMED || current.paymentId() == null) {
                throw new ApiFailure(409, "NOT_CONFIRMED", "Pickup requires a confirmed paid booking");
            }
            if (!current.pickupDate().equals(now.atOffset(ZoneOffset.UTC).atZoneSameInstant(BUSINESS_ZONE).toLocalDate())) {
                throw new ApiFailure(409, "PICKUP_DATE", "Pickup is allowed only on the scheduled date");
            }
            if (!"AVAILABLE".equals(fleet.availabilityStatus())
                    || bookings.existsByVehicleIdAndBookingStatus(vehicle, Status.PICKED_UP)) {
                throw new ApiFailure(409, "NOT_AVAILABLE", "Vehicle is unavailable or already out");
            }
            booking.pickup(request.actor(), now, input.notes());
            bookings.flush();
            return booking.view(now, true);
        });
    }

    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public View recordReturn(Jwt jwt, long id, UUID key, HandoverInput input) {
        var request = request(jwt, "return/" + id, key, input);
        long vehicle = bookings.findById(id).orElseThrow(this::missing).vehicleId();
        return once(request, 200, () -> {
            gates.lockExisting(vehicle);
            var booking = lockBooking(id);
            var now = bookings.now();
            if (booking.view(now).bookingStatus() != Status.PICKED_UP) {
                throw new ApiFailure(409, "NOT_PICKED_UP", "Return requires a picked-up booking");
            }
            booking.recordReturn(request.actor(), now, input.notes());
            bookings.flush();
            View view = booking.view(now, true);
            events.returned(view, key);
            return view;
        });
    }

    private Booking lockBooking(long id) {
        try {
            jdbc.queryForObject("SELECT booking_id FROM bookings WHERE booking_id=? FOR UPDATE", Long.class, id);
        } catch (org.springframework.dao.EmptyResultDataAccessException absent) {
            throw missing();
        }
        return bookings.findById(id).orElseThrow(this::missing);
    }

    @Scheduled(fixedDelay = 30000)
    public void expire() {
        for (long id : bookings.due()) {
            tx.executeWithoutResult(s -> {
                gates.lockExisting(id);
                events.expireDue(id);
            });
        }
    }

    private record Request(long actor, String operation, String key, String digest) {}

    private Request request(Jwt jwt, String operation, UUID key, Object body) {
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(body));
            return new Request(Long.parseLong(jwt.getSubject()), operation, key.toString(), HexFormat.of().formatHex(digest));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private View replay(Request r) {
        var rows = jdbc.query("""
            SELECT body_digest, response_body FROM request_keys WHERE actor=? AND operation=? AND request_key=?
            """, (rs, n) -> {
                if (!r.digest.equals(rs.getString(1))) {
                    throw new ApiFailure(409, "KEY_REUSED", "Request key already used for different input");
                }
                String response = rs.getString(2);
                return response == null ? null : json.readValue(response, View.class);
            }, r.actor, r.operation, r.key);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    // The unique key serializes identical retries even if they target different vehicles.
    private View once(Request r, int status, Supplier<View> change) {
        for (int attempt = 1; ; attempt++) {
            try {
                return tx.execute(s -> persist(r, status, change));
            } catch (PessimisticLockingFailureException busy) {
                if (attempt >= 3) throw new ApiFailure(409, "BUSY", "Retry with the same request key");
                try {
                    Thread.sleep(ThreadLocalRandom.current().nextInt(10, 51));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new ApiFailure(503, "INTERRUPTED", "Retry with the same request key");
                }
            }
        }
    }

    private View persist(Request r, int status, Supplier<View> change) {
        jdbc.update("""
            INSERT INTO request_keys(actor,operation,request_key,body_digest,created_at)
            VALUES (?,?,?,?,UTC_TIMESTAMP(6)) ON DUPLICATE KEY UPDATE actor=actor
            """, r.actor, r.operation, r.key, r.digest);
        View previous = replay(r);
        if (previous != null) return previous;
        View view = change.get();
        jdbc.update("""
            UPDATE request_keys SET resource_id=?, result_status=?, response_body=?
            WHERE actor=? AND operation=? AND request_key=?
            """, Long.parseLong(view.bookingId()), status, json.writeValueAsString(view), r.actor, r.operation, r.key);
        return view;
    }

    private ApiFailure missing() { return new ApiFailure(404, "NOT_FOUND", "Booking not found"); }
    private ApiFailure overlap() { return new ApiFailure(409, "OVERLAP", "Vehicle is reserved for these dates"); }
}
