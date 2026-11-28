package com.carrental.dto.booking;

import com.carrental.enums.States.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;

public final class BookingDtos {
    private BookingDtos() {}

    public record Create(@NotNull @Positive Long carId, @NotNull LocalDate pickupDate, @NotNull LocalDate returnDate) {}
    public record Status(@NotNull Booking status) {}
    public record Filters(String q, Booking status, LocalDate from, LocalDate to, Integer page, Integer size) {}
    public record CarSummary(long id, String brand, String model, int manufactureYear, String category, String location, String image) {}
    public record PaymentSummary(long id, Payment status, boolean refundRequired, String refundStatus) {}
    public record View(long id, long customerId, String customerName, CarSummary car, LocalDate pickupDate, LocalDate returnDate,
                       String pickupLocation, String returnLocation, BigDecimal dailyPrice, BigDecimal total, String currency,
                       Booking status, Instant expiresAt, Instant createdAt, PaymentSummary payment, boolean cancellable) {}
}
