package com.carrental.service;

import com.carrental.config.AppSettings;
import com.carrental.dto.car.CarDtos.Page;
import com.carrental.dto.payment.PaymentDtos.*;
import com.carrental.entity.Transaction;
import com.carrental.enums.States.*;
import com.carrental.exception.ApiException;
import com.carrental.repository.Store;
import com.carrental.util.Crypto;
import com.fasterxml.jackson.databind.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.transaction.annotation.Isolation.READ_COMMITTED;

@Service
public class PaymentService {
    private final Store store;
    private final BookingService bookings;
    private final RazorpayClient gateway;
    private final AppSettings settings;
    private final ObjectMapper json;
    private final JdbcTemplate jdbc;

    public PaymentService(Store store, BookingService bookings, RazorpayClient gateway,
                          AppSettings settings, ObjectMapper json, JdbcTemplate jdbc) {
        this.store = store;
        this.bookings = bookings;
        this.gateway = gateway;
        this.settings = settings;
        this.json = json;
        this.jdbc = jdbc;
    }

    @Transactional(isolation = READ_COMMITTED)
    public Order order(long actor, long id) {
        var locked = bookings.lock(id);
        BookingService.owner(locked.booking(), actor);
        var payment = locked.payment();
        if (!bookings.payable(locked) || finalPayment(payment)) throw ApiException.conflict("This booking is no longer payable");
        if (payment.gatewayOrderId == null) {
            var order = gateway.order(id, minor(payment), payment.currency);
            String orderId = order.path("id").asText();
            if (!orderId.matches("order_[A-Za-z0-9]{1,74}")
                || order.path("amount").asLong(-1) != minor(payment)
                || !payment.currency.equals(order.path("currency").asText())) {
                throw ApiException.unavailable("Gateway order did not match the requested payment");
            }
            payment.gatewayOrderId = orderId;
            payment.status = Payment.PENDING;
        }
        return new Order(settings.razorpayKey(), payment.gatewayOrderId, minor(payment), payment.currency);
    }

    @Transactional(isolation = READ_COMMITTED)
    public View verify(long actor, Verify input) {
        var locked = bookings.lock(input.bookingId());
        BookingService.owner(locked.booking(), actor);
        var payment = locked.payment();
        if (!input.orderId().equals(payment.gatewayOrderId) || !Crypto.verifies(settings.razorpaySecret(),
            (payment.gatewayOrderId + "|" + input.paymentId()).getBytes(StandardCharsets.UTF_8), input.signature())) {
            throw ApiException.bad("Payment signature could not be verified");
        }
        var entity = gateway.payment(input.paymentId());
        if (!input.paymentId().equals(entity.path("id").asText())) throw ApiException.conflict("Payment reference mismatch");
        applyPayment(locked, entity);
        return view(payment);
    }

    @Transactional(isolation = READ_COMMITTED)
    public void webhook(byte[] body, String signature, String eventId) {
        if (body.length > 262144 || !Crypto.verifies(settings.razorpayWebhook(), body, signature)
            || eventId == null || !eventId.matches("[A-Za-z0-9_-]{1,100}")) throw ApiException.bad("Invalid webhook");
        JsonNode event;
        try {
            event = json.readTree(body);
        } catch (IOException ex) {
            throw ApiException.bad("Invalid webhook body");
        }
        if (event == null) throw ApiException.bad("Invalid webhook body");
        String type = event.path("event").asText();
        var payload = event.path("payload");
        if (type.equals("payment.captured") || type.equals("payment.failed") || type.equals("order.paid")) {
            var entity = payload.path("payment").path("entity");
            String order = entity.path("order_id").asText();
            var id = store.first(Long.class,
                "select p.bookingId from Transaction p where p.gatewayOrderId = :id", Map.of("id", order));
            if (id.isPresent()) {
                var locked = bookings.lock(id.get());
                if (claimEvent(eventId)) applyPayment(locked, entity);
            }
        } else if (type.equals("refund.processed") || type.equals("refund.failed") || type.equals("refund.created")) {
            var entity = payload.path("refund").path("entity");
            var id = store.first(Long.class, "select p.bookingId from Transaction p where p.gatewayPaymentId = :id",
                Map.of("id", entity.path("payment_id").asText()));
            if (id.isPresent()) {
                var locked = bookings.lock(id.get());
                if (claimEvent(eventId)) applyRefund(locked.payment(), entity);
            }
        }
    }

    private boolean claimEvent(String eventId) {
        try {
            jdbc.update("INSERT INTO webhook_events(event_id, created_at) VALUES (?, CURRENT_TIMESTAMP)", eventId);
            return true;
        } catch (DuplicateKeyException ex) {
            return false;
        }
    }

    @Transactional(readOnly = true)
    public View get(long actor, long id) {
        var payment = store.get(Transaction.class, id);
        BookingService.owner(store.get(com.carrental.entity.Reservation.class, payment.bookingId), actor);
        return view(payment);
    }

    @Transactional(readOnly = true)
    public Page<View> list(Payment status, int page, int size) {
        if (page < 0 || page > 100000 || size < 1 || size > 100) throw ApiException.bad("Invalid page");
        var condition = status == null ? "" : " where p.status = :status";
        var parameters = status == null ? Map.<String, Object>of() : Map.<String, Object>of("status", status);
        var rows = store.list(Transaction.class, "from Transaction p" + condition + " order by p.id desc", parameters, page * size, size);
        return new Page<>(rows.stream().map(PaymentService::view).toList(),
            store.count("select count(p) from Transaction p" + condition, parameters), page, size);
    }

    @Transactional(isolation = READ_COMMITTED)
    public void expire(long id) {
        var locked = bookings.lock(id);
        if (bookings.expired(locked.booking())) bookings.change(locked, Booking.CANCELLED, null, "Payment hold expired");
    }

    @Transactional(isolation = READ_COMMITTED)
    public void reconcile(long id) {
        var locked = bookings.lock(id);
        var payment = locked.payment();
        if (payment.gatewayOrderId == null) return;
        if (payment.refundRequired && payment.status == Payment.PAID) {
            if (!"failed".equals(payment.refundStatus)) {
                var result = payment.refundId == null ? gateway.refund(payment.gatewayPaymentId, minor(payment))
                    : gateway.refundStatus(payment.gatewayPaymentId, payment.refundId);
                applyRefund(payment, result);
            }
        } else if (!finalPayment(payment)) {
            for (var candidate : gateway.payments(payment.gatewayOrderId)) {
                if (candidate.path("captured").asBoolean()) {
                    applyPayment(locked, candidate);
                    break;
                }
            }
        }
        payment.checkedAt = Instant.now();
    }

    private void applyPayment(BookingService.Locked locked, JsonNode entity) {
        var payment = locked.payment();
        String paymentId = entity.path("id").asText();
        if (!entity.path("order_id").asText().equals(payment.gatewayOrderId)
            || !paymentId.matches("pay_[A-Za-z0-9]{1,76}") || entity.path("amount").asLong(-1) != minor(payment)
            || !entity.path("currency").asText().equals(payment.currency)) {
            throw ApiException.conflict("Gateway payment does not match the booking");
        }
        if (finalPayment(payment)) return;
        String state = entity.path("status").asText();
        if (state.equals("failed")) {
            payment.status = Payment.FAILED;
            return;
        }
        if (!state.equals("captured") || !entity.path("captured").asBoolean()) return;
        payment.gatewayPaymentId = paymentId;
        payment.method = entity.path("method").asText("").replaceAll("[^a-zA-Z0-9_-]", "");
        if (payment.method.length() > 30) payment.method = null;
        payment.paidAt = Instant.now();
        payment.status = Payment.PAID;
        if (bookings.payable(locked)) {
            bookings.change(locked, Booking.CONFIRMED, null, "Razorpay capture verified");
        } else {
            if (locked.booking().status == Booking.PENDING) {
                bookings.change(locked, Booking.CANCELLED, null, "Payment arrived after the hold expired");
            }
            payment.refundRequired = true;
            payment.checkedAt = null;
        }
    }

    private void applyRefund(Transaction payment, JsonNode refund) {
        if (payment.status != Payment.PAID || !payment.refundRequired
            || !refund.path("payment_id").asText().equals(payment.gatewayPaymentId)
            || refund.path("amount").asLong(-1) != minor(payment)) return;
        var id = refund.path("id").asText();
        var state = refund.path("status").asText();
        if (!id.matches("rfnd_[A-Za-z0-9]{1,75}") || !java.util.Set.of("pending", "processed", "failed").contains(state)) return;
        if (payment.refundId != null && !payment.refundId.equals(id)) return;
        if ("failed".equals(payment.refundStatus) && state.equals("pending")) return;
        payment.refundId = id;
        payment.refundStatus = state;
        if (state.equals("processed")) {
            payment.status = Payment.REFUNDED;
            payment.refundRequired = false;
        }
    }

    static View view(Transaction p) {
        return new View(p.id, p.bookingId, p.gatewayOrderId, p.gatewayPaymentId, p.amount, p.currency,
            p.method, p.status, p.refundRequired, p.refundId, p.refundStatus, p.paidAt);
    }
    private static boolean finalPayment(Transaction p) { return p.status == Payment.PAID || p.status == Payment.REFUNDED; }
    private static long minor(Transaction p) { return p.amount.movePointRight(2).longValueExact(); }
}
