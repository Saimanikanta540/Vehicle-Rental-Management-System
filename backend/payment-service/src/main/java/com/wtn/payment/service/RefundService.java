package com.wtn.payment.service;

import com.wtn.payment.exception.ApiFailure;
import com.wtn.payment.repository.PaymentRepository;
import com.wtn.payment.service.BookingClient.Snapshot;
import java.time.*;
import java.util.*;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import static com.wtn.payment.service.EventLog.require;

@Service
public class RefundService {
    private final PaymentRepository payments;
    private final BookingClient bookings;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final EventLog events;
    private final boolean enabled;

    public RefundService(PaymentRepository payments, BookingClient bookings, JdbcTemplate jdbc,
                         TransactionTemplate tx, EventLog events, @Value("${events.enabled:true}") boolean enabled) {
        this.payments = payments;
        this.bookings = bookings;
        this.jdbc = jdbc;
        this.tx = tx;
        this.events = events;
        this.enabled = enabled;
    }

    @KafkaListener(topics="refund-requests", groupId=EventLog.GROUP, autoStartup="${events.enabled:true}")
    public void receive(ConsumerRecord<String,String> record) {
        var event = events.parse(record);
        if (!jdbc.queryForList("SELECT event_id FROM inbox WHERE consumer=? AND event_id=?",
                String.class, EventLog.GROUP, event.eventId().toString()).isEmpty()) return;
        var booking = bookings.get(Long.parseLong(event.aggregateId()));
        require(released(booking, record.key()));
        tx.executeWithoutResult(status -> {
            if (events.first(event)) reverse(booking, Long.parseLong(record.key()), event.correlationId(), event.data());
        });
    }

    private boolean released(Snapshot booking, String payment) {
        return "CANCELLED".equals(booking.bookingStatus()) || "EXPIRED".equals(booking.bookingStatus())
            || (booking.paymentId() != null && !booking.paymentId().equals(payment));
    }

    private void reverse(Snapshot booking, long id, UUID correlation, Map<String,String> request) {
        var payment = payments.lock(id).orElseThrow(IllegalArgumentException::new);
        var view = payment.view(null);
        var fields = PaymentService.fields(view, payment.customerId());
        require("SUCCESSFUL".equals(view.paymentStatus()) && booking.bookingId().equals(view.bookingId())
            && booking.customerId().equals(fields.get("customerId")) && booking.currency().equals(view.currency())
            && booking.totalAmount().toPlainString().equals(view.amount()));
        if (request != null) require(request.entrySet().containsAll(fields.entrySet()));
        if (!jdbc.queryForList("SELECT payment_id FROM reversals WHERE payment_id=?", Long.class, id).isEmpty()) return;

        var now = payments.now();
        jdbc.update("""
            INSERT INTO reversals(payment_id,state,refund_ref,updated_at) VALUES (?,'REFUNDED',?,?)
            """, id, "REF-" + id, now);
        payment.reversed(now);
        payments.flush();
        fields.put("refundedAt", now.toInstant(ZoneOffset.UTC).toString());
        events.append("PaymentRefunded", "payment-events", view.bookingId(), correlation,
            view.paymentId(), payment.version(), fields);
    }

    // Also repair a missing refund request. Never hold a row lock across the service call.
    @Scheduled(initialDelay=60000, fixedDelay=60000)
    public void reconcile() {
        if (!enabled) return;
        var candidates = jdbc.query("""
            SELECT payment_id,booking_id,correlation_id FROM payments p
            WHERE payment_status='SUCCESSFUL' AND updated_at < UTC_TIMESTAMP(6)-INTERVAL 1 MINUTE
            AND NOT EXISTS (SELECT 1 FROM reversals r WHERE r.payment_id=p.payment_id)
            ORDER BY checked_at,payment_id LIMIT 20
            """, (rs,n) -> new Candidate(rs.getLong(1), rs.getLong(2), UUID.fromString(rs.getString(3))));
        for (var row : candidates) {
            jdbc.update("UPDATE payments SET checked_at=UTC_TIMESTAMP(6) WHERE payment_id=?", row.payment());
            try {
                var b = bookings.get(row.booking());
                if (released(b, Long.toString(row.payment()))) {
                    tx.executeWithoutResult(status -> reverse(b, row.payment(), row.correlation(), null));
                }
            } catch (ApiFailure unavailable) {
                // A later pass retries the lookup.
            }
        }
    }

    private record Candidate(long payment, long booking, UUID correlation) {}
}
