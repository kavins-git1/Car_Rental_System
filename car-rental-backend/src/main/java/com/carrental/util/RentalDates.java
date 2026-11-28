package com.carrental.util;

import com.carrental.config.AppSettings;
import com.carrental.exception.ApiException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

@Component
public class RentalDates {
    private final AppSettings settings;
    public RentalDates(AppSettings settings) { this.settings = settings; }
    public LocalDate today() { return LocalDate.now(settings.zone()); }

    public long days(LocalDate pickup, LocalDate end) {
        if (pickup == null || end == null || pickup.isBefore(today()) || !pickup.isBefore(end)) {
            throw ApiException.bad("Choose a pickup date today or later and a return date after pickup");
        }
        return ChronoUnit.DAYS.between(pickup, end);
    }
}
