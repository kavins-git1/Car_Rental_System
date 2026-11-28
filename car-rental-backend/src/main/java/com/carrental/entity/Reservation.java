package com.carrental.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.math.BigDecimal;
import com.carrental.enums.States.*;

@Entity
@Table(name = "bookings")
public class Reservation extends Timestamped {
    public Long customerId;
    public Long carId;
    public LocalDate pickupDate;
    public LocalDate returnDate;
    public String pickupLocation;
    public String returnLocation;
    public BigDecimal dailyPrice;
    public BigDecimal total;
    public String currency = "INR";
    @Enumerated(EnumType.STRING) public Booking status = Booking.PENDING;
    public Instant expiresAt;
}
