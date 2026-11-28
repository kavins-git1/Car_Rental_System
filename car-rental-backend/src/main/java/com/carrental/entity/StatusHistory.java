package com.carrental.entity;

import jakarta.persistence.*;
import java.time.Instant;
import com.carrental.enums.States.*;

@Entity
@Table(name = "booking_status_history")
public class StatusHistory extends Identified {
    public Long bookingId;
    public Long actorId;
    @Enumerated(EnumType.STRING) public Booking status;
    public String reason;
    public Instant createdAt = Instant.now();
}
