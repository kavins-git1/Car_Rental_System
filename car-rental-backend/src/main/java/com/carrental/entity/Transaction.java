package com.carrental.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.math.BigDecimal;
import com.carrental.enums.States.*;

@Entity
@Table(name = "payments")
public class Transaction extends Timestamped {
    public Long bookingId;
    public String gatewayOrderId;
    public String gatewayPaymentId;
    public BigDecimal amount;
    public String currency;
    public String method;
    @Enumerated(EnumType.STRING) public Payment status = Payment.CREATED;
    public Instant paidAt;
    public String refundId;
    public String refundStatus;
    public boolean refundRequired;
    public Instant checkedAt;
}
