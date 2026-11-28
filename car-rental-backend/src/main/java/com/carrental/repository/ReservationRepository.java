package com.carrental.repository;

import com.carrental.entity.Reservation;
import com.carrental.enums.States.Booking;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    @Query("""
        select count(b) from Reservation b
        where b.carId = :car and b.pickupDate < :end and b.returnDate > :start
        and (b.status = :confirmed or (b.status = :pending and b.expiresAt > :now))
        """)
    long overlaps(long car, LocalDate start, LocalDate end, Instant now, Booking confirmed, Booking pending);
}
