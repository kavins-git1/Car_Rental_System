package com.carrental.service;

import com.carrental.config.AppSettings;
import com.carrental.dto.booking.BookingDtos.*;
import com.carrental.dto.car.CarDtos.Page;
import com.carrental.entity.*;
import com.carrental.enums.States.*;
import com.carrental.exception.ApiException;
import com.carrental.repository.*;
import com.carrental.util.RentalDates;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.transaction.annotation.Isolation.READ_COMMITTED;

@Service
public class BookingService {
    record Locked(Vehicle car, Reservation booking, Transaction payment) {}
    private final Store store;
    private final ReservationRepository reservations;
    private final CarService cars;
    private final RentalDates dates;
    private final AppSettings settings;
    private final Audit audit;

    public BookingService(Store store, ReservationRepository reservations, CarService cars,
                          RentalDates dates, AppSettings settings, Audit audit) {
        this.store = store;
        this.reservations = reservations;
        this.cars = cars;
        this.dates = dates;
        this.settings = settings;
        this.audit = audit;
    }

    @Transactional(isolation = READ_COMMITTED)
    public View create(long actor, Create input) {
        long days = dates.days(input.pickupDate(), input.returnDate());
        var car = store.lock(Vehicle.class, input.carId());
        if (car.status != Car.ACTIVE) throw ApiException.conflict("This car is unavailable");
        if (reservations.overlaps(car.id, input.pickupDate(), input.returnDate(), Instant.now(), Booking.CONFIRMED, Booking.PENDING) > 0) {
            throw ApiException.conflict("This car is already reserved for some of those dates");
        }
        var booking = new Reservation();
        booking.customerId = actor;
        booking.carId = car.id;
        booking.pickupDate = input.pickupDate();
        booking.returnDate = input.returnDate();
        booking.pickupLocation = booking.returnLocation = car.location;
        booking.dailyPrice = car.dailyPrice;
        booking.total = car.dailyPrice.multiply(BigDecimal.valueOf(days));
        if (booking.total.precision() > 14 || input.returnDate().getYear() > 9999) {
            throw ApiException.bad("This rental exceeds the supported booking range");
        }
        booking.expiresAt = Instant.now().plus(Duration.ofMinutes(settings.holdMinutes()));
        store.add(booking);
        record(booking, actor, "Rental hold created");

        var payment = new Transaction();
        payment.bookingId = booking.id;
        payment.amount = booking.total;
        payment.currency = booking.currency;
        store.add(payment);
        return view(booking, car, payment);
    }

    @Transactional(readOnly = true)
    public View get(long actor, long id, boolean admin) {
        var booking = store.get(Reservation.class, id);
        if (!admin) owner(booking, actor);
        return view(booking, store.get(Vehicle.class, booking.carId), paymentFor(id));
    }

    @Transactional(readOnly = true)
    public Page<View> list(Long customer, Filters filters) {
        int page = filters.page() == null ? 0 : filters.page();
        int size = filters.size() == null ? 12 : filters.size();
        if (page < 0 || page > 100000 || size < 1 || size > 100) throw ApiException.bad("Invalid page");
        var where = new StringBuilder(" from Reservation b where 1=1");
        Map<String, Object> params = new HashMap<>();
        if (customer != null) {
            where.append(" and b.customerId = :customer");
            params.put("customer", customer);
        }
        if (filters.status() != null) {
            where.append(" and b.status = :status");
            params.put("status", filters.status());
        }
        if (filters.from() != null) {
            where.append(" and b.returnDate > :fromDate");
            params.put("fromDate", filters.from());
        }
        if (filters.to() != null) {
            where.append(" and b.pickupDate <= :toDate");
            params.put("toDate", filters.to());
        }
        if (filters.q() != null && !filters.q().isBlank()) {
            String q = filters.q().strip().replaceFirst("^#", "");
            where.append("""
                and (cast(b.id as string) = :id or exists
                  (select u.id from User u where u.id = b.customerId
                   and lower(concat(u.name, ' ', u.email)) like :q escape '!'))
                """);
            params.put("id", q);
            params.put("q", "%" + CarService.escape(q) + "%");
        }
        var count = store.count("select count(b)" + where, params);
        var entries = store.list(Reservation.class, "select b" + where + " order by b.id desc", params, page * size, size);
        return new Page<>(entries.stream().map(b -> view(b, store.get(Vehicle.class, b.carId), paymentFor(b.id))).toList(),
            count, page, size);
    }

    @Transactional(isolation = READ_COMMITTED)
    public View cancel(long actor, long id) {
        var locked = lock(id);
        owner(locked.booking, actor);
        if (locked.booking.status != Booking.CANCELLED) {
            if (!canCancel(locked.booking)) throw ApiException.conflict("This booking is past its cancellation window");
            change(locked, Booking.CANCELLED, actor, "Cancelled by customer");
        }
        return view(locked.booking, locked.car, locked.payment);
    }

    @Transactional(isolation = READ_COMMITTED)
    public View adminStatus(long actor, long id, Booking next) {
        var locked = lock(id);
        var current = locked.booking.status;
        if (current == next) return view(locked.booking, locked.car, locked.payment);
        boolean allowed = switch (next) {
            case REJECTED -> current == Booking.PENDING;
            case CANCELLED -> canCancel(locked.booking);
            case COMPLETED -> current == Booking.CONFIRMED && !locked.booking.returnDate.isAfter(dates.today());
            default -> false;
        };
        if (!allowed) throw ApiException.conflict("This booking cannot move to that status");
        change(locked, next, actor, "Updated by admin");
        audit.record(actor, "BOOKING_" + next, id);
        return view(locked.booking, locked.car, locked.payment);
    }

    Locked lock(long id) {
        long carId = store.first(Long.class, "select b.carId from Reservation b where b.id = :id", Map.of("id", id))
            .orElseThrow(ApiException::missing);
        var car = store.lock(Vehicle.class, carId);
        var booking = store.lock(Reservation.class, id);
        var paymentId = store.first(Long.class, "select p.id from Transaction p where p.bookingId = :id", Map.of("id", id))
            .orElseThrow(ApiException::missing);
        return new Locked(car, booking, store.lock(Transaction.class, paymentId));
    }

    Transaction paymentFor(long id) {
        return store.first(Transaction.class, "from Transaction p where p.bookingId = :id", Map.of("id", id))
            .orElseThrow(ApiException::missing);
    }

    boolean payable(Locked locked) {
        var booking = locked.booking;
        return booking.status == Booking.PENDING && booking.expiresAt.isAfter(Instant.now())
            && locked.car.status == Car.ACTIVE && !booking.pickupDate.isBefore(dates.today());
    }

    void change(Locked locked, Booking next, Long actor, String reason) {
        locked.booking.status = next;
        if ((next == Booking.CANCELLED || next == Booking.REJECTED) && locked.payment.status == Payment.PAID) {
            locked.payment.refundRequired = true;
            locked.payment.checkedAt = null;
        }
        record(locked.booking, actor, reason);
    }

    boolean expired(Reservation booking) {
        return booking.status == Booking.PENDING
            && (!booking.expiresAt.isAfter(Instant.now()) || booking.pickupDate.isBefore(dates.today()));
    }

    static void owner(Reservation booking, long id) {
        if (booking.customerId != id) throw ApiException.missing();
    }

    private boolean canCancel(Reservation booking) {
        return booking.status == Booking.PENDING || (booking.status == Booking.CONFIRMED && dates.today().isBefore(booking.pickupDate));
    }

    private void record(Reservation booking, Long actor, String reason) {
        var history = new StatusHistory();
        history.bookingId = booking.id;
        history.actorId = actor;
        history.status = booking.status;
        history.reason = reason;
        store.add(history);
    }

    private View view(Reservation booking, Vehicle car, Transaction payment) {
        var photos = cars.images(car.id);
        var carView = new CarSummary(car.id, car.brand, car.model, car.manufactureYear, car.category, car.location,
            photos.isEmpty() ? null : photos.getFirst().url);
        var user = store.get(User.class, booking.customerId);
        var paymentView = new PaymentSummary(payment.id, payment.status, payment.refundRequired, payment.refundStatus);
        return new View(booking.id, user.id, user.name, carView, booking.pickupDate, booking.returnDate, booking.pickupLocation,
            booking.returnLocation, booking.dailyPrice, booking.total, booking.currency, booking.status, booking.expiresAt,
            booking.createdAt, paymentView, canCancel(booking));
    }
}
