package com.wtn.booking.service;

import com.wtn.booking.dto.BookingDtos.View;
import com.wtn.booking.entity.Booking.Status;
import com.wtn.booking.repository.BookingRepository;
import java.util.*;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import static com.wtn.booking.service.EventLog.require;

@Service
public class BookingEvents {
    private final EventLog events;
    private final JdbcTemplate jdbc;
    private final BookingRepository bookings;
    private final FleetGates gates;
    private final TransactionTemplate tx;

    public BookingEvents(EventLog events, JdbcTemplate jdbc, BookingRepository bookings,
                         FleetGates gates, TransactionTemplate tx) {
        this.events = events;
        this.jdbc = jdbc;
        this.bookings = bookings;
        this.gates = gates;
        this.tx = tx;
    }

    private void lifecycle(View b, UUID correlation, String type, Map<String,String> extra) {
        var data = new HashMap<>(extra);
        data.put("bookingId", b.bookingId());
        data.put("customerId", b.customerId());
        data.put("vehicleId", b.vehicleId());
        events.append(type, "booking-events", b.bookingId(), correlation, b.bookingId(), b.version(), data);
    }

    void created(View b, UUID correlation) {
        lifecycle(b, correlation, "BookingCreated", Map.of("pickupDate", b.pickupDate().toString(),
            "returnDate", b.returnDate().toString(), "totalAmount", b.totalAmount(),
            "currency", b.currency(), "expiresAt", b.expiresAt().toString()));
    }

    void returned(View b, UUID correlation) {
        lifecycle(b, correlation, "VehicleReturned", Map.of("returnedAt", b.handover().returnedAt().toString()));
    }

    void cancelled(View b, UUID correlation, String reason) {
        lifecycle(b, correlation, "BookingCancelled", Map.of("reasonCode", reason));
        if (b.paymentId() != null) refund(b, b.paymentId(), correlation, "CANCELLED");
    }

    private void refund(View b, String payment, UUID correlation, String reason) {
        if (jdbc.update("""
            UPDATE booking_payments SET refund_status='PENDING'
            WHERE payment_id=? AND booking_id=? AND refund_status IS NULL AND outcome='SUCCESSFUL'
            """, payment, b.bookingId()) == 1) {
            events.append("RefundRequested", "refund-requests", payment, correlation, b.bookingId(), b.version(),
                Map.of("bookingId", b.bookingId(), "customerId", b.customerId(), "paymentId", payment,
                    "amount", b.totalAmount(), "currency", b.currency(), "reasonCode", reason));
        }
    }

    private View current(long id) {
        return bookings.findById(id).orElseThrow().view(bookings.now());
    }

    void expireDue(long vehicle) {
        var ids = jdbc.queryForList("""
            SELECT booking_id FROM bookings WHERE vehicle_id=? AND booking_status='PENDING_PAYMENT'
            AND expires_at <= UTC_TIMESTAMP(6)
            """, Long.class, vehicle);
        for (long id : ids) expire(id, UUID.randomUUID());
    }

    private void expire(long id, UUID correlation) {
        if (bookings.expire(id) == 1) {
            View b = current(id);
            lifecycle(b, correlation, "BookingExpired", Map.of("expiresAt", b.expiresAt().toString()));
        }
    }

    @KafkaListener(topics="payment-events", groupId=EventLog.GROUP, autoStartup="${events.enabled:true}")
    public void receive(ConsumerRecord<String,String> record) {
        var event = events.parse(record);
        tx.executeWithoutResult(status -> {
            if (events.first(event)) apply(event);
        });
    }

    private void apply(EventLog.Event event) {
        var data = event.data();
        long id = Long.parseLong(data.get("bookingId"));
        long payment = Long.parseLong(event.aggregateId());
        UUID correlation = event.correlationId();
        var vehicles = jdbc.queryForList("SELECT vehicle_id FROM bookings WHERE booking_id=?", Long.class, id);
        require(!vehicles.isEmpty());
        gates.lockExisting(vehicles.getFirst());
        jdbc.queryForObject("SELECT booking_id FROM bookings WHERE booking_id=? FOR UPDATE", Long.class, id);
        View b = current(id);
        require(b.customerId().equals(data.get("customerId")) && b.currency().equals(data.get("currency"))
            && b.totalAmount().equals(data.get("amount")));

        boolean refunded = event.eventType().equals("PaymentRefunded");
        boolean failed = event.eventType().equals("PaymentFailed");
        String outcome = failed ? "FAILED" : "SUCCESSFUL";
        // Bind each payment identity once, even for released holds and differently identified replays.
        int inserted = jdbc.update("""
            INSERT IGNORE INTO booking_payments(payment_id,booking_id,outcome,event_version,refund_status)
            VALUES (?,?,?,?,?)
            """, payment, id, outcome, event.aggregateVersion(), refunded ? "REFUNDED" : null);
        if (inserted == 0) {
            require(jdbc.queryForObject("""
                SELECT COUNT(*) FROM booking_payments WHERE payment_id=? AND booking_id=? AND outcome=?
                """, Integer.class, payment, id, outcome) == 1);
            if (!refunded) return;
        }
        if (refunded) {
            require(b.bookingStatus() == Status.CANCELLED || b.bookingStatus() == Status.EXPIRED
                || (b.paymentId() != null && !b.paymentId().equals(event.aggregateId())));
            jdbc.update("""
                UPDATE booking_payments SET refund_status='REFUNDED',event_version=?
                WHERE payment_id=? AND event_version < ?
                """, event.aggregateVersion(), payment, event.aggregateVersion());
            return;
        }

        if (failed) {
            if (b.bookingStatus() == Status.PENDING_PAYMENT && bookings.cancel(id, "PAYMENT_FAILED") == 1) {
                cancelled(current(id), correlation, "PAYMENT_FAILED");
            } else {
                expire(id, correlation);
            }
        } else if (bookings.confirm(id, payment) == 1) {
            lifecycle(current(id), correlation, "BookingConfirmed", Map.of("paymentId", event.aggregateId(),
                "pickupDate", b.pickupDate().toString(), "returnDate", b.returnDate().toString()));
        } else {
            expire(id, correlation);
            View released = current(id);
            if (!event.aggregateId().equals(released.paymentId())) {
                refund(released, event.aggregateId(), correlation,
                    released.paymentId() == null ? released.bookingStatus().name() : "SECOND_CHARGE");
            }
        }
    }
}
