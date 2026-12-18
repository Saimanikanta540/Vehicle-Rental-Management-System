package com.wtn.booking;

import com.wtn.booking.dto.BookingDtos.*;
import com.wtn.booking.entity.Booking.Status;
import com.wtn.booking.exception.ApiFailure;
import com.wtn.booking.service.*;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import tools.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="BOOKING_TEST_DB", matches="booking_db_test")
@SpringBootTest(properties = {"events.enabled=false", "eureka.client.enabled=false", "booking.hold-minutes=15",
    "spring.datasource.url=jdbc:mysql://localhost:3306/booking_db_test"})
class BookingMySqlTest {
    @Autowired BookingService service;
    @Autowired org.springframework.transaction.support.TransactionTemplate tx;
    final Jwt staff = Jwt.withTokenValue("staff").header("alg","RS256").subject("23").claim("role","STAFF").build();
    final HandoverInput notes = new HandoverInput("Checked keys");
    @Autowired BookingEvents events;
    @Autowired JsonMapper json;
    final long payment = ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);
    @Autowired FleetGates gates;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean RentalClient client;
    @MockitoBean JwtDecoder decoder;
    final long vehicle = ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);
    final LocalDate start = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(5);
    final long customer = ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);
    final Jwt owner = token(customer);

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) {
        String key = UUID.randomUUID().toString();
        registry.add("services.internal-key", () -> key);
    }

    Jwt token(long id) {
        return Jwt.withTokenValue("customer").header("alg","RS256").subject(Long.toString(id))
            .claim("role","CUSTOMER").build();
    }

    void authenticate(Jwt jwt) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,
            List.of(new SimpleGrantedAuthority("ROLE_" + jwt.getClaimAsString("role")))));
    }

    @BeforeEach void setup() {
        authenticate(owner);
        when(client.vehicle(vehicle)).thenReturn(new RentalClient.Vehicle(Long.toString(vehicle),
            new BigDecimal("2500.00"), "INR", "AVAILABLE", 2L));
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    Create input(int first, int last) {
        return new Create(vehicle, start.plusDays(first), start.plusDays(last), new BigDecimal("2500.00"), "INR");
    }

    View create(int first, int last) {
        return service.create(owner, UUID.randomUUID(), input(first, last));
    }

    boolean free() {
        return service.unavailable(new Availability(List.of(vehicle), start, start.plusDays(3))).isEmpty();
    }

    void conflict(Runnable action) {
        assertEquals(409, assertThrows(ApiFailure.class, action::run).status);
    }

    @Test void createSnapshotRetrieveHistoryAndReplay() {
        var key = UUID.randomUUID();
        var view = service.create(owner, key, input(0,3));
        assertEquals(Status.PENDING_PAYMENT, view.bookingStatus());
        assertEquals(3, view.days());
        assertEquals("7500.00", view.totalAmount());
        assertEquals("2500.00", view.dailyRate());
        assertEquals("INR", view.currency());
        assertEquals(owner.getSubject(), view.customerId());
        var storedExpiry = jdbc.queryForObject("SELECT expires_at FROM bookings WHERE booking_id=?",
            LocalDateTime.class, view.bookingId());
        assertEquals(storedExpiry.toInstant(ZoneOffset.UTC), view.expiresAt());
        assertEquals(900L, jdbc.queryForObject("SELECT TIMESTAMPDIFF(SECOND,created_at,expires_at) FROM bookings WHERE booking_id=?",
            Long.class, view.bookingId()));
        assertEquals(view, service.get(owner, Long.parseLong(view.bookingId())));
        assertEquals(List.of(view), service.history(customer, Status.PENDING_PAYMENT, 0, 1).items());
        assertEquals(view, service.create(owner, key, input(0,3)));
        conflict(() -> service.create(owner, key, input(0,4)));
    }

    @Test void adjacentAndSeparatedIntervalsSucceedWhileOverlapsFail() {
        create(0,3);
        conflict(() -> create(0,3));
        conflict(() -> create(1,2));
        conflict(() -> create(-1,4));
        conflict(() -> create(2,5));
        create(3,5);
        create(-2,0);
        create(6,7);
    }

    @Test void foreignCustomerCannotReadOrCancel() {
        long id = Long.parseLong(create(0,3).bookingId());
        Jwt other = token(1 + customer);
        authenticate(other);
        assertEquals(404, assertThrows(ApiFailure.class, () -> service.get(other, id)).status);
        assertEquals(404, assertThrows(ApiFailure.class, () -> service.cancel(other, id, UUID.randomUUID(),
            new Cancel("foreign"))).status);
        assertThrows(AccessDeniedException.class, () -> service.history(customer, null, 0, 10));
        assertFalse(free());
    }

    @Test void cancellationReleasesAndReplays() {
        long id = Long.parseLong(create(0,3).bookingId());
        var key = UUID.randomUUID();
        var reason = new Cancel("Change of plans");
        var result = service.cancel(owner, id, key, reason);
        assertEquals(Status.CANCELLED, result.bookingStatus());
        assertEquals(result, service.cancel(owner, id, key, reason));
        conflict(() -> service.cancel(owner, id, key, new Cancel("Changed")));
        assertTrue(free());
        create(0,3);
    }

    long elapsedHold() {
        long id = Long.parseLong(create(0,3).bookingId());
        jdbc.update("UPDATE bookings SET expires_at=UTC_TIMESTAMP(6) WHERE booking_id=?", id);
        return id;
    }

    @Test void elapsedIsFreeBeforeAndAfterRepeatedSweep() {
        long id = elapsedHold();
        assertTrue(free());
        assertEquals(Status.EXPIRED, service.get(owner, id).bookingStatus());
        service.expire();
        service.expire();
        assertEquals(1, service.get(owner, id).version());
        create(0,3);
    }

    <T> List<T> race(List<Supplier<T>> actions) throws Exception {
        var barrier = new CyclicBarrier(actions.size());
        try (var pool = Executors.newFixedThreadPool(actions.size())) {
            List<Future<T>> futures = new ArrayList<>();
            for (var action : actions) {
                futures.add(pool.submit(() -> {
                    authenticate(owner);
                    try {
                        barrier.await(10, TimeUnit.SECONDS);
                        return action.get();
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                }));
            }
            List<T> results = new ArrayList<>();
            for (var future : futures) results.add(future.get(45, TimeUnit.SECONDS));
            return results;
        }
    }

    @Test void exactlyOneWinnerOnEmptyVehicle() throws Exception {
        Supplier<Integer> attempt = () -> {
            try { create(0,3); return 201; }
            catch (ApiFailure ex) { return ex.status; }
        };
        var results = race(List.of(attempt, attempt));
        assertEquals(List.of(201,409), results.stream().sorted().toList());
        assertEquals(1, service.history(customer, null, 0, 10).total());
    }

    @Test void concurrentDuplicateReturnsOneBooking() throws Exception {
        var key = UUID.randomUUID();
        Supplier<View> attempt = () -> service.create(owner, key, input(0,3));
        var results = race(List.of(attempt, attempt));
        assertEquals(results.getFirst(), results.getLast());
        assertEquals(1, service.history(customer, null, 0, 10).total());
    }

    @Test void cancellationCannotWinAtOrAfterExpiry() throws Exception {
        long id = elapsedHold();
        Supplier<Boolean> cancel = () -> {
            conflict(() -> service.cancel(owner, id, UUID.randomUUID(), new Cancel("Too late")));
            return true;
        };
        race(List.of(cancel, () -> { service.expire(); return true; }));
        assertEquals(Status.EXPIRED, service.get(owner, id).bookingStatus());
        assertTrue(free());
    }

    @Test void freezePreventsStaleAllocationAndMaintenanceCannotDisplaceAHold() {
        var token = UUID.randomUUID();
        gates.freeze(vehicle, new Freeze(token, 2L, false));
        conflict(() -> create(0,3));
        gates.finish(vehicle, new Finish(token, true, 3L, false));
        conflict(() -> create(0,3));
        when(client.vehicle(vehicle)).thenReturn(new RentalClient.Vehicle(Long.toString(vehicle),
            new BigDecimal("2500.00"), "INR", "AVAILABLE", 3L));
        create(0,3);
        conflict(() -> gates.freeze(vehicle, new Freeze(UUID.randomUUID(), 3L, true)));
    }

    ConsumerRecord<String,String> event(long id, String type, String amount) {
        var data = new HashMap<>(Map.of("bookingId", Long.toString(id), "customerId", owner.getSubject(),
            "paymentId", Long.toString(payment), "amount", amount, "currency", "INR"));
        if (type.equals("PaymentFailed")) data.put("reasonCode", "DECLINED");
        if (type.equals("PaymentRefunded")) data.put("refundedAt", Instant.now().toString());
        var envelope = new EventLog.Event(UUID.randomUUID(), type, 1, Instant.now(), "payment-service",
            UUID.randomUUID(), Long.toString(payment), type.equals("PaymentRefunded") ? 2 : 1, data);
        return new ConsumerRecord<>("test-phase52-events", 0, 0, Long.toString(id), json.writeValueAsString(envelope));
    }

    int count(long id, String type) {
        return jdbc.queryForObject("""
            SELECT COUNT(*) FROM outbox WHERE envelope->>'$.aggregateId'=? AND envelope->>'$.eventType'=?
            """, Integer.class, Long.toString(id), type);
    }

    @Test void matchesPaymentAndIgnoresDuplicateAndStaleEvents() {
        long id = Long.parseLong(create(0,3).bookingId());
        var success = event(id,"PaymentSuccessful","7500.00");
        events.receive(success);
        events.receive(success);
        events.receive(event(id,"PaymentSuccessful","7500.00"));
        assertEquals(Status.CONFIRMED, service.snapshot(id).bookingStatus());
        assertEquals(Long.toString(payment), service.snapshot(id).paymentId());
        assertEquals(1, count(id,"BookingCreated"));
        assertEquals(1, count(id,"BookingConfirmed"));
        service.cancel(owner,id,UUID.randomUUID(),new Cancel("Changed"));
        events.receive(event(id,"PaymentRefunded","7500.00"));
        events.receive(event(id,"PaymentSuccessful","7500.00"));
        assertEquals(Status.CANCELLED,service.snapshot(id).bookingStatus());
        assertEquals(1,count(id,"RefundRequested"));
        assertEquals("REFUNDED",jdbc.queryForObject(
            "SELECT refund_status FROM booking_payments WHERE payment_id=?",String.class,payment));
    }

    @Test void declineReleasesHoldAndMismatchRollsBackInbox() {
        long id = Long.parseLong(create(0,3).bookingId());
        var invalid = event(id,"PaymentSuccessful","1.00");
        assertThrows(IllegalArgumentException.class, () -> events.receive(invalid));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM inbox WHERE event_id=?",Integer.class,
            json.readTree(invalid.value()).path("eventId").stringValue()));
        assertEquals(Status.PENDING_PAYMENT,service.snapshot(id).bookingStatus());
        events.receive(event(id,"PaymentFailed","7500.00"));
        assertEquals(Status.CANCELLED,service.snapshot(id).bookingStatus());
        assertTrue(free());
    }

    @Test void cancellationAndSuccessProduceOneRefund() throws Exception {
        long id = Long.parseLong(create(0,3).bookingId());
        race(List.of(() -> { events.receive(event(id,"PaymentSuccessful","7500.00")); return true; },
            () -> { service.cancel(owner,id,UUID.randomUUID(),new Cancel("Changed")); return true; }));
        assertEquals(Status.CANCELLED,service.snapshot(id).bookingStatus());
        assertEquals(1,count(id,"RefundRequested"));
    }

    @Test void expiryAndDelayedSuccessCannotRestoreHold() throws Exception {
        long id = elapsedHold();
        race(List.of(() -> { events.receive(event(id,"PaymentSuccessful","7500.00")); return true; },
            () -> { service.expire(); return true; }));
        assertEquals(Status.EXPIRED,service.snapshot(id).bookingStatus());
        assertEquals(1,count(id,"BookingExpired"));
        assertEquals(1,count(id,"RefundRequested"));
        assertEquals(0,count(id,"BookingConfirmed"));
    }

    long confirmedToday() {
        authenticate(owner);
        long id = Long.parseLong(create(-5,-2).bookingId());
        events.receive(event(id,"PaymentSuccessful","7500.00"));
        authenticate(staff);
        return id;
    }

    @Test void handoverReplayHistoryAndRelease() {
        long id = confirmedToday();
        var pickupKey = UUID.randomUUID();
        var pickup = service.pickup(staff,id,pickupKey,notes);
        assertEquals(Status.PICKED_UP,pickup.bookingStatus());
        assertEquals("23",pickup.handover().pickupStaffId());
        assertEquals(2,pickup.version());
        assertEquals(pickup,service.pickup(staff,id,pickupKey,notes));
        conflict(() -> service.pickup(staff,id,pickupKey,new HandoverInput("Different")));
        authenticate(owner);
        conflict(() -> service.cancel(owner,id,UUID.randomUUID(),new Cancel("Already out")));
        assertNull(service.get(owner,id).handover().pickupNotes());
        var dates = new Availability(List.of(vehicle),start.minusDays(5),start.minusDays(2));
        assertTrue(service.unavailable(dates).contains(vehicle));
        authenticate(staff);
        var returnKey = UUID.randomUUID();
        var result = service.recordReturn(staff,id,returnKey,notes);
        assertEquals(Status.RETURNED,result.bookingStatus());
        assertEquals(3,result.version());
        assertEquals(result,service.recordReturn(staff,id,returnKey,notes));
        assertEquals(result,service.get(staff,id));
        assertTrue(service.unavailable(dates).isEmpty());
        assertEquals(1,count(id,"VehicleReturned"));
        var event = json.readTree(jdbc.queryForObject("""
            SELECT envelope FROM outbox WHERE topic='booking-events' AND partition_key=?
            AND envelope->>'$.eventType'='VehicleReturned'
            """,String.class,Long.toString(id)));
        assertEquals(returnKey.toString(),event.path("correlationId").stringValue());
        assertEquals(result.version(),event.path("aggregateVersion").longValue());
        assertEquals(result.handover().returnedAt(),Instant.parse(event.path("data").path("returnedAt").stringValue()));
        assertEquals(result.handover().pickedUpAt(),jdbc.queryForObject(
            "SELECT picked_up_at FROM handovers WHERE booking_id=?",LocalDateTime.class,id).toInstant(ZoneOffset.UTC));
        assertEquals(result.handover().returnedAt(),jdbc.queryForObject(
            "SELECT returned_at FROM handovers WHERE booking_id=?",LocalDateTime.class,id).toInstant(ZoneOffset.UTC));
        authenticate(owner);
        var history = service.history(customer,Status.RETURNED,0,10).items().getFirst();
        assertEquals(result.handover().returnedAt(),history.handover().returnedAt());
        assertNull(history.handover().returnStaffId());
        assertNull(history.handover().returnNotes());
    }

    @Test void concurrentPickupAndReturnHaveOneWinnerEach() throws Exception {
        long id = confirmedToday();
        for (boolean pickup : List.of(true,false)) {
            Supplier<Integer> attempt = () -> {
                authenticate(staff);
                try {
                    if (pickup) service.pickup(staff,id,UUID.randomUUID(),notes);
                    else service.recordReturn(staff,id,UUID.randomUUID(),notes);
                    return 200;
                } catch (ApiFailure ex) {
                    return ex.status;
                }
            };
            assertEquals(List.of(200,409),race(List.of(attempt,attempt)).stream().sorted().toList());
        }
        assertEquals(1,count(id,"VehicleReturned"));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM handovers WHERE booking_id=?",Integer.class,id));
    }

    @Test void rolledBackReturnLeavesRentalOutAndCanRetry() {
        long id = confirmedToday();
        service.pickup(staff,id,UUID.randomUUID(),notes);
        var key = UUID.randomUUID();
        tx.executeWithoutResult(status -> {
            service.recordReturn(staff,id,key,notes);
            assertEquals(1,count(id,"VehicleReturned"));
            status.setRollbackOnly();
        });
        assertEquals(Status.PICKED_UP,service.snapshot(id).bookingStatus());
        assertNull(service.snapshot(id).handover().returnedAt());
        assertEquals(0,count(id,"VehicleReturned"));
        service.recordReturn(staff,id,key,notes);
        assertEquals(1,count(id,"VehicleReturned"));
    }

    @Test void overdueVehicleBlocksSecondHandoverUntilActualReturn() {
        long first = confirmedToday();
        service.pickup(staff,first,UUID.randomUUID(),notes);
        // Advance only this test rental's dates to simulate yesterday's missed return.
        jdbc.update("""
            UPDATE bookings SET pickup_date=pickup_date-INTERVAL 4 DAY, return_date=return_date-INTERVAL 4 DAY
            WHERE booking_id=?
            """,first);
        assertFalse(free());
        // A later confirmed booking can already exist when the previous renter overruns.
        jdbc.update("""
            INSERT INTO bookings(customer_id,vehicle_id,pickup_date,return_date,days,daily_rate,currency,total_amount,
                booking_status,payment_id,expires_at,created_at,updated_at,version)
            SELECT customer_id,vehicle_id,pickup_date+INTERVAL 4 DAY,return_date+INTERVAL 4 DAY,days,daily_rate,
                currency,total_amount,'CONFIRMED',?,expires_at,created_at,updated_at,1
            FROM bookings WHERE booking_id=?
            """,payment+1,first);
        long second = jdbc.queryForObject("SELECT booking_id FROM bookings WHERE payment_id=?",Long.class,payment+1);
        conflict(() -> service.pickup(staff,second,UUID.randomUUID(),notes));
        service.recordReturn(staff,first,UUID.randomUUID(),notes);
        assertEquals(Status.PICKED_UP,service.pickup(staff,second,UUID.randomUUID(),notes).bookingStatus());
    }

    final Jwt admin = Jwt.withTokenValue("admin").header("alg","RS256").subject("24").claim("role","ADMIN").build();

    long returnedRental() {
        long id = confirmedToday();
        service.pickup(staff, id, UUID.randomUUID(), notes);
        service.recordReturn(staff, id, UUID.randomUUID(), notes);
        authenticate(owner);
        return id;
    }

    @Test void feedbackPersistsAndReplaysOnlyForOwner() {
        long id = returnedRental();
        UUID key = UUID.randomUUID();
        var input = new FeedbackInput(json.readTree("5"), "Excellent");
        var result = service.feedback(owner, id, key, input);
        assertEquals(5, result.rating());
        assertEquals("Excellent", result.comment());
        assertEquals(result, service.feedback(owner, id, key, input));
        conflict(() -> service.feedback(owner, id, key, new FeedbackInput(json.readTree("2"), null)));
        conflict(() -> service.feedback(owner, id, UUID.randomUUID(), input));
        assertEquals(result, service.get(owner, id).feedback());
        assertEquals(result, service.history(customer, Status.RETURNED, 0, 10).items().getFirst().feedback());
        assertEquals(result.createdAt(), jdbc.queryForObject(
            "SELECT created_at FROM feedback WHERE booking_id=?", LocalDateTime.class, id).toInstant(ZoneOffset.UTC));
        assertNull(service.snapshot(id).feedback());
        authenticate(admin);
        assertNull(service.get(admin, id).feedback());
        assertNull(service.history(customer, null, 0, 10).items().getFirst().feedback());
        authenticate(staff);
        assertNull(service.get(staff, id).feedback());
    }

    @Test void concurrentFeedbackHasOneWinner() throws Exception {
        long id = returnedRental();
        Supplier<Integer> attempt = () -> {
            authenticate(owner);
            try {
                service.feedback(owner, id, UUID.randomUUID(), new FeedbackInput(json.readTree("4"), null));
                return 201;
            } catch (ApiFailure ex) {
                return ex.status;
            }
        };
        assertEquals(List.of(201,409), race(List.of(attempt,attempt)).stream().sorted().toList());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM feedback WHERE booking_id=?", Integer.class, id));
    }

    @Test void summaryGroupsEffectiveStatusesAndExcludesEndDate() {
        tx.executeWithoutResult(transaction -> {
            transaction.setRollbackOnly();
            long seed = Long.parseLong(create(0,3).bookingId());
            authenticate(admin);
            LocalDate from = LocalDate.of(8500, 1, 1);
            LocalDate to = from.plusDays(10);
            assertEquals(0, service.summary(from, to).total());
            for (var status : Status.values()) {
                jdbc.update("""
                    INSERT INTO bookings(customer_id,vehicle_id,pickup_date,return_date,days,daily_rate,currency,
                        total_amount,booking_status,expires_at,created_at,updated_at,version)
                    SELECT customer_id,vehicle_id,?, ?,1,daily_rate,currency,daily_rate,?,
                        UTC_TIMESTAMP(6)+INTERVAL 1 DAY,created_at,updated_at,0 FROM bookings WHERE booking_id=?
                    """, from, from.plusDays(1), status.name(), seed);
            }
            for (var date : List.of(from.minusDays(1), to.minusDays(1), to)) {
                jdbc.update("""
                    INSERT INTO bookings(customer_id,vehicle_id,pickup_date,return_date,days,daily_rate,currency,
                        total_amount,booking_status,expires_at,created_at,updated_at,version)
                    SELECT customer_id,vehicle_id,?,?,1,daily_rate,currency,daily_rate,'PENDING_PAYMENT',
                        UTC_TIMESTAMP(6)-INTERVAL 1 DAY,created_at,updated_at,0 FROM bookings WHERE booking_id=?
                    """, date, date.plusDays(1), seed);
            }
            var summary = service.summary(from, to);
            assertEquals(Status.values().length + 1, summary.total());
            for (var status : Status.values()) {
                assertEquals(status == Status.EXPIRED ? 2L : 1L, summary.counts().get(status));
            }
        });
    }
}
