package com.carrental.dto.car;

import com.carrental.enums.States.Car;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class CarDtos {
    private CarDtos() {}

    public record Page<T>(List<T> items, long total, int page, int size) {}
    public record Image(long id, String url, String mimeType, long sizeBytes, boolean primaryImage) {}
    public record VehicleView(long id, String brand, String model, int manufactureYear, BigDecimal dailyPrice,
                              String category, String transmission, String fuelType, int seats, String location,
                              String description, Car status, List<Image> images) {}
    public record Input(@NotBlank @Size(max=60) String brand, @NotBlank @Size(max=80) String model,
                        @Min(1900) int manufactureYear,
                        @NotNull @DecimalMin("1.00") @Digits(integer=10,fraction=2) BigDecimal dailyPrice,
                        @NotBlank @Size(max=40) String category, @NotBlank @Size(max=30) String transmission,
                        @NotBlank @Size(max=30) String fuelType, @Min(1) @Max(20) int seats,
                        @NotBlank @Size(max=120) String location,
                        @NotBlank @Size(max=3000) String description) {}
    public record Status(@NotNull Car status) {}
    public record Filters(String q, String category, String transmission, String fuelType, Integer seats,
                          BigDecimal minPrice, BigDecimal maxPrice, String location, Car status,
                          LocalDate pickupDate, LocalDate returnDate, String sort, Integer page, Integer size) {}
    public record Availability(boolean available, long days, BigDecimal total, String currency) {}
}
