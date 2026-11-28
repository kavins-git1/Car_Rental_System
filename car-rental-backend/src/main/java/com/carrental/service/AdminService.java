package com.carrental.service;

import com.carrental.dto.admin.DashboardView;
import com.carrental.dto.admin.DashboardView.RevenueMonth;
import com.carrental.dto.auth.AuthDtos.AccountView;
import com.carrental.dto.booking.BookingDtos.Filters;
import com.carrental.dto.car.CarDtos.Page;
import com.carrental.entity.User;
import com.carrental.enums.States.*;
import com.carrental.exception.ApiException;
import com.carrental.repository.Store;
import com.carrental.config.AppSettings;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.YearMonth;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminService {
    private final Store store;
    private final BookingService bookings;
    private final AuthService auth;
    private final Audit audit;
    private final JdbcTemplate jdbc;
    private final AppSettings settings;

    public AdminService(Store store, BookingService bookings, AuthService auth, Audit audit, JdbcTemplate jdbc, AppSettings settings) {
        this.store = store;
        this.bookings = bookings;
        this.auth = auth;
        this.audit = audit;
        this.jdbc = jdbc;
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public DashboardView dashboard() {
        long totalCars = store.count("select count(c) from Vehicle c where c.status <> :archived", Map.of("archived", Car.ARCHIVED));
        long activeCars = store.count("select count(c) from Vehicle c where c.status = :active", Map.of("active", Car.ACTIVE));
        var totals = new EnumMap<Booking, Long>(Booking.class);
        jdbc.query("SELECT status, COUNT(*) AS total FROM bookings GROUP BY status", row -> {
            totals.put(Booking.valueOf(row.getString("status")), row.getLong("total"));
        });
        var months = new ArrayList<RevenueMonth>();
        var current = YearMonth.now(settings.zone());
        for (int offset = 5; offset >= 0; offset--) {
            var month = current.minusMonths(offset);
            var start = Timestamp.from(month.atDay(1).atStartOfDay(settings.zone()).toInstant());
            var end = Timestamp.from(month.plusMonths(1).atDay(1).atStartOfDay(settings.zone()).toInstant());
            BigDecimal amount = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM payments
                WHERE status = 'PAID' AND refund_required = FALSE AND paid_at >= ? AND paid_at < ?
                """, BigDecimal.class, start, end);
            months.add(new RevenueMonth(month.toString(), amount));
        }
        var recent = bookings.list(null, new Filters(null, null, null, null, 0, 4));
        return new DashboardView(totalCars, activeCars, totals.values().stream().mapToLong(Long::longValue).sum(),
            totals.getOrDefault(Booking.PENDING, 0L), totals.getOrDefault(Booking.CONFIRMED, 0L),
            totals.getOrDefault(Booking.COMPLETED, 0L), totals.getOrDefault(Booking.CANCELLED, 0L),
            totals.getOrDefault(Booking.REJECTED, 0L), months.getLast().amount(), months, recent.items());
    }

    @Transactional(readOnly = true)
    public Page<AccountView> accounts(Role role, String keyword, int page, int size) {
        if (page < 0 || page > 100000 || size < 1 || size > 100) throw ApiException.bad("Invalid page");
        var params = new HashMap<String, Object>();
        params.put("role", role);
        var where = " from User u where u.role = :role";
        if (keyword != null && !keyword.isBlank()) {
            where += " and lower(concat(u.name, ' ', u.email)) like :q escape '!'";
            params.put("q", "%" + CarService.escape(keyword) + "%");
        }
        var users = store.list(User.class, "select u" + where + " order by u.id desc", params, page * size, size);
        return new Page<>(users.stream().map(AccountView::of).toList(), store.count("select count(u)" + where, params), page, size);
    }

    @Transactional
    public AccountView status(long admin, long id, Account status) {
        var user = store.lock(User.class, id);
        if (user.role != Role.CUSTOMER) throw ApiException.missing();
        if (user.status != status) {
            user.status = status;
            if (status == Account.BLOCKED) auth.revokeUser(id);
            audit.record(admin, "CUSTOMER_" + status, id);
        }
        return AccountView.of(user);
    }

    @Transactional(readOnly = true)
    public Page<com.carrental.dto.booking.BookingDtos.View> history(long id, Filters filters) {
        if (store.get(User.class, id).role != Role.CUSTOMER) throw ApiException.missing();
        return bookings.list(id, filters);
    }
}
