package com.carrental.dto.payment;

import com.carrental.enums.States.Payment;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

public final class PaymentDtos {
    private PaymentDtos() {}

    public record CreateOrder(@Positive long bookingId) {}
    public record Verify(@Positive long bookingId, @NotBlank @Pattern(regexp="pay_[A-Za-z0-9]+") @Size(max=80) String paymentId,
                         @NotBlank @Pattern(regexp="order_[A-Za-z0-9]+") @Size(max=80) String orderId,
                         @Pattern(regexp="[0-9a-fA-F]{64}") @NotNull String signature) {}
    public record Order(String key, String orderId, long amount, String currency) {}
    public record View(long id, long bookingId, String orderId, String paymentId, BigDecimal amount, String currency,
                       String method, Payment status, boolean refundRequired, String refundId, String refundStatus, Instant paidAt) {}
}
