package com.wtn.payment.service;

import com.wtn.payment.dto.PaymentDtos.*;
import com.wtn.payment.entity.Payment;
import com.wtn.payment.exception.ApiFailure;
import com.wtn.payment.repository.PaymentRepository;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@Service
public class PaymentService {
    private final PaymentRepository payments;
    private final BookingClient bookings;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final JsonMapper json;
    private final EventLog events;
    private final boolean decline;

    public PaymentService(PaymentRepository payments, BookingClient bookings, JdbcTemplate jdbc,
                          TransactionTemplate tx, JsonMapper json, EventLog events, Environment env) {
        this.payments = payments;
        this.bookings = bookings;
        this.jdbc = jdbc;
        this.tx = tx;
        this.json = json;
        this.events = events;
        decline = env.matchesProfiles("local") && env.getProperty("payment.simulate-decline", Boolean.class, false);
    }

    private String digest(Request request) {
        try {
            var input = request.bookingId() + ":" + request.paymentMethod();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private View replay(long actor, UUID key, String digest) {
        var results = jdbc.query("""
            SELECT body_digest,response_body FROM request_keys WHERE actor=? AND operation='pay' AND request_key=?
            """, (rs,n) -> {
                if (!digest.equals(rs.getString(1))) {
                    throw new ApiFailure(409, "KEY_REUSED", "Key already used for another request");
                }
                String response = rs.getString(2);
                return response == null ? null : json.readValue(response, View.class);
            }, actor, key.toString());
        return results.isEmpty() ? null : results.getFirst();
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    public View pay(Jwt jwt, UUID key, Request request) {
        long actor = Long.parseLong(jwt.getSubject());
        String digest = digest(request);
        View previous = replay(actor, key, digest);
        if (previous != null) return previous;
        var b = bookings.get(request.bookingId());
        return tx.execute(status -> {
            jdbc.update("""
                INSERT INTO request_keys(actor,operation,request_key,body_digest,created_at)
                VALUES (?,'pay',?,?,UTC_TIMESTAMP(6)) ON DUPLICATE KEY UPDATE actor=actor
                """, actor, key.toString(), digest);
            View stored = replay(actor, key, digest);
            if (stored != null) return stored;
            if (!jwt.getSubject().equals(b.customerId())) throw missing();
            var now = payments.now();
            if (!"PENDING_PAYMENT".equals(b.bookingStatus()) || b.paymentId() != null
                    || !b.expiresAt().isAfter(now.toInstant(ZoneOffset.UTC))) {
                throw new ApiFailure(409, "NOT_PAYABLE", "Booking is no longer payable");
            }

            // The simulator has no external side effects. Rollback also undoes the simulated charge.
            var payment = payments.saveAndFlush(new Payment(request.bookingId(), actor, b.totalAmount(),
                key.toString(), now));
            payment.settle(decline);
            payments.flush();
            View result = payment.view(null);
            if (!decline) {
                jdbc.update("""
                    INSERT INTO invoices(payment_id,invoice_number,issued_at,amount,currency)
                    VALUES (?,?,?,?,?)
                    """, result.paymentId(), "INV-" + result.paymentId(), now, b.totalAmount(), b.currency());
            }
            var data = fields(result, actor);
            if (decline) data.put("reasonCode", "DECLINED");
            events.append(decline ? "PaymentFailed" : "PaymentSuccessful", "payment-events", result.bookingId(),
                key, result.paymentId(), payment.version(), data);
            jdbc.update("""
                UPDATE request_keys SET resource_id=?, result_status=202, response_body=?
                WHERE actor=? AND operation='pay' AND request_key=?
                """, result.paymentId(), json.writeValueAsString(result), actor, key.toString());
            return result;
        });
    }

    static Map<String,String> fields(View view, long customer) {
        var data = new HashMap<String,String>();
        data.put("bookingId", view.bookingId());
        data.put("customerId", Long.toString(customer));
        data.put("paymentId", view.paymentId());
        data.put("amount", view.amount());
        data.put("currency", view.currency());
        return data;
    }

    private ApiFailure missing() { return new ApiFailure(404, "NOT_FOUND", "Resource not found"); }

    @PreAuthorize("hasAnyRole('CUSTOMER','ADMIN')")
    public View get(Jwt jwt, long booking) {
        var payment = payments.findByBookingId(booking).orElseThrow(this::missing);
        if (!"ADMIN".equals(jwt.getClaimAsString("role"))
                && payment.customerId() != Long.parseLong(jwt.getSubject())) throw missing();
        var states = jdbc.queryForList("SELECT state FROM reversals WHERE payment_id=?", String.class,
            payment.view(null).paymentId());
        return payment.view(states.isEmpty() ? null : states.getFirst());
    }

    @PreAuthorize("hasAnyRole('CUSTOMER','ADMIN')")
    public Invoice invoice(Jwt jwt, long booking) {
        View view = get(jwt, booking);
        var invoices = jdbc.query("""
            SELECT invoice_number,issued_at,amount,currency FROM invoices WHERE payment_id=?
            """, (rs,n) -> new Invoice(rs.getString(1), view.paymentId(), view.bookingId(),
                rs.getObject(2, LocalDateTime.class).toInstant(ZoneOffset.UTC), rs.getBigDecimal(3).toPlainString(),
                rs.getString(4), view.refundStatus()), view.paymentId());
        if (invoices.isEmpty()) throw new ApiFailure(409, "NO_INVOICE", "Invoice not issued");
        return invoices.getFirst();
    }
}
