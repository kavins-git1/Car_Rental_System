package com.carrental.dto.admin;

import com.carrental.dto.booking.BookingDtos.View;
import java.math.BigDecimal;
import java.util.List;

public record DashboardView(long totalCars, long activeCars, long totalBookings, long pendingBookings,
                            long confirmedBookings, long completedBookings, long cancelledBookings, long rejectedBookings,
                            BigDecimal revenue, List<RevenueMonth> monthlyRevenue, List<View> recentBookings) {
    public record RevenueMonth(String month, BigDecimal amount) {}
}
