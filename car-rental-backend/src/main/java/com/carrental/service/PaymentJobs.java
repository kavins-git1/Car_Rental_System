package com.carrental.service;

import java.time.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PaymentJobs {
    private static final Logger LOG = LoggerFactory.getLogger(PaymentJobs.class);
    private final JdbcTemplate jdbc;
    private final PaymentService payments;
    private final RazorpayClient gateway;

    public PaymentJobs(JdbcTemplate jdbc, PaymentService payments, RazorpayClient gateway) {
        this.jdbc = jdbc;
        this.payments = payments;
        this.gateway = gateway;
    }

    @Scheduled(fixedDelay=30000)
    public void expire() {
        var ids = jdbc.queryForList("""
            SELECT id FROM bookings WHERE status = 'PENDING' AND expires_at <= CURRENT_TIMESTAMP
            ORDER BY expires_at LIMIT 100
            """, Long.class);
        for (long id : ids) payments.expire(id);
    }

    @Scheduled(fixedDelay=60000, initialDelay=10000)
    public void reconcile() {
        if (!gateway.enabled()) return;
        var cutoff = java.sql.Timestamp.from(Instant.now().minus(Duration.ofDays(30)));
        var due = java.sql.Timestamp.from(Instant.now().minus(Duration.ofMinutes(1)));
        var ids = jdbc.queryForList("""
            SELECT booking_id FROM payments WHERE gateway_order_id IS NOT NULL
              AND (checked_at IS NULL OR checked_at < ?)
              AND ((refund_required = TRUE AND (refund_status IS NULL OR refund_status <> 'failed'))
                OR (status IN ('PENDING', 'FAILED') AND created_at >= ?))
            ORDER BY refund_required DESC, checked_at, id LIMIT 30
            """, Long.class, due, cutoff);
        for (long id : ids) {
            try {
                payments.reconcile(id);
            } catch (RuntimeException ex) {
                LOG.warn("Payment reconciliation will retry booking {}", id);
                jdbc.update("UPDATE payments SET checked_at = CURRENT_TIMESTAMP WHERE booking_id = ?", id);
            }
        }
    }
}
