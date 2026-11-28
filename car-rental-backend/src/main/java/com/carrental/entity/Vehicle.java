package com.carrental.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import com.carrental.enums.States.*;

@Entity
@Table(name = "cars")
public class Vehicle extends Timestamped {
    public String brand;
    public String model;
    public int manufactureYear;
    public BigDecimal dailyPrice;
    public String category;
    public String transmission;
    public String fuelType;
    public int seats;
    public String location;
    public String description;
    @Enumerated(EnumType.STRING) public Car status = Car.INACTIVE;
}
