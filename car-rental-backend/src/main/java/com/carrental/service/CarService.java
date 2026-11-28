package com.carrental.service;

import com.carrental.dto.car.CarDtos.*;
import com.carrental.entity.*;
import com.carrental.enums.States.*;
import com.carrental.exception.ApiException;
import com.carrental.repository.*;
import com.carrental.util.RentalDates;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.transaction.annotation.Isolation.READ_COMMITTED;

@Service
public class CarService {
    private final Store store;
    private final ReservationRepository reservations;
    private final RentalDates dates;
    private final Audit audit;

    public CarService(Store store, ReservationRepository reservations, RentalDates dates, Audit audit) {
        this.store = store;
        this.reservations = reservations;
        this.dates = dates;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<VehicleView> list(Filters filters, boolean admin) {
        StringBuilder where = new StringBuilder(" from Vehicle c where 1=1");
        Map<String, Object> params = new HashMap<>();
        int page = filters.page() == null ? 0 : filters.page();
        int size = filters.size() == null ? 9 : filters.size();
        if (page < 0 || page > 100000 || size < 1 || size > 100) throw ApiException.bad("Invalid page");
        if (!admin || filters.status() != null) add(where, params, "c.status = :status", "status", admin ? filters.status() : Car.ACTIVE);
        if (has(filters.q())) add(where, params, """
            lower(concat(c.brand, ' ', c.model, ' ', c.category, ' ', c.description, ' ', c.fuelType, ' ', c.transmission, ' ', c.location))
                like :q escape '!'
            """, "q", "%" + escape(filters.q()) + "%");
        exact(where, params, "category", filters.category());
        exact(where, params, "transmission", filters.transmission());
        exact(where, params, "fuelType", filters.fuelType());
        exact(where, params, "location", filters.location());
        if (filters.seats() != null) add(where, params, "c.seats >= :seats", "seats", filters.seats());
        if (filters.minPrice() != null) add(where, params, "c.dailyPrice >= :min", "min", filters.minPrice());
        if (filters.maxPrice() != null) add(where, params, "c.dailyPrice <= :max", "max", filters.maxPrice());
        if (filters.minPrice() != null && filters.maxPrice() != null && filters.minPrice().compareTo(filters.maxPrice()) > 0) {
            throw ApiException.bad("Minimum price must be less than or equal to maximum price");
        }
        if (filters.pickupDate() != null || filters.returnDate() != null) {
            dates.days(filters.pickupDate(), filters.returnDate());
            where.append("""
                 and not exists (select b.id from Reservation b where b.carId = c.id
                   and b.pickupDate < :end and b.returnDate > :start
                   and (b.status = :confirmed or (b.status = :pending and b.expiresAt > :now)))
                """);
            params.putAll(Map.of("start", filters.pickupDate(), "end", filters.returnDate(), "now", Instant.now(),
                "confirmed", Booking.CONFIRMED, "pending", Booking.PENDING));
        }
        String order = switch (Objects.toString(filters.sort(), "")) {
            case "price-asc" -> "c.dailyPrice asc, c.id desc";
            case "price-desc" -> "c.dailyPrice desc, c.id desc";
            case "year" -> "c.manufactureYear desc, c.id desc";
            default -> "c.id desc";
        };
        long total = store.count("select count(c)" + where, params);
        var cars = store.list(Vehicle.class, "select c" + where + " order by " + order, params, page * size, size);
        var images = cars.isEmpty() ? Map.<Long,List<CarImage>>of() : store.list(CarImage.class,
            "from CarImage i where i.carId in :ids order by i.primaryImage desc, i.id", Map.of("ids", cars.stream().map(c -> c.id).toList()),
            0, size * 8).stream().collect(Collectors.groupingBy(i -> i.carId));
        return new Page<>(cars.stream().map(c -> view(c, images.getOrDefault(c.id, List.of()))).toList(), total, page, size);
    }

    @Transactional(readOnly = true)
    public List<String> locations() {
        return store.list(String.class, "select distinct c.location from Vehicle c where c.status = :status order by c.location",
            Map.of("status", Car.ACTIVE), 0, 500);
    }

    @Transactional(readOnly = true)
    public VehicleView get(long id, boolean admin) {
        var car = store.get(Vehicle.class, id);
        if (!admin && car.status != Car.ACTIVE) throw ApiException.missing();
        return view(car, images(id));
    }

    @Transactional(readOnly = true)
    public Availability availability(long id, LocalDate pickup, LocalDate end) {
        long days = dates.days(pickup, end);
        var car = store.get(Vehicle.class, id);
        if (car.status != Car.ACTIVE) throw ApiException.missing();
        boolean free = reservations.overlaps(id, pickup, end, Instant.now(), Booking.CONFIRMED, Booking.PENDING) == 0;
        return new Availability(free, days, car.dailyPrice.multiply(BigDecimal.valueOf(days)), "INR");
    }

    @Transactional
    public VehicleView create(long actor, Input input) {
        var car = new Vehicle();
        apply(car, input);
        store.add(car);
        audit.record(actor, "CAR_CREATED", car.id);
        return view(car, List.of());
    }

    @Transactional(isolation = READ_COMMITTED)
    public VehicleView update(long actor, long id, Input input) {
        var car = store.lock(Vehicle.class, id);
        if (car.status == Car.ARCHIVED) throw ApiException.conflict("Archived cars cannot be edited");
        apply(car, input);
        audit.record(actor, "CAR_UPDATED", id);
        return view(car, images(id));
    }

    @Transactional(isolation = READ_COMMITTED)
    public VehicleView status(long actor, long id, Car next) {
        var car = store.lock(Vehicle.class, id);
        var photos = images(id);
        if (car.status == next) return view(car, photos);
        if (car.status == Car.ARCHIVED) throw ApiException.conflict("Archived cars cannot be relisted");
        if (next == Car.ACTIVE && photos.isEmpty()) throw ApiException.conflict("Upload a photo before listing this car");
        if (next != Car.ACTIVE && store.count("""
            select count(b) from Reservation b where b.carId = :id and b.returnDate >= :today
            and (b.status = :confirmed or (b.status = :pending and b.expiresAt > :now))
            """, Map.of("id", id, "today", dates.today(), "now", Instant.now(),
                "confirmed", Booking.CONFIRMED, "pending", Booking.PENDING)) > 0) {
            throw ApiException.conflict("Resolve upcoming reservations before changing availability");
        }
        car.status = next;
        audit.record(actor, "CAR_" + next, id);
        return view(car, photos);
    }

    List<CarImage> images(long id) {
        return store.list(CarImage.class, "from CarImage i where i.carId = :id order by i.primaryImage desc, i.id",
            Map.of("id", id), 0, 8);
    }

    static VehicleView view(Vehicle car, List<CarImage> images) {
        return new VehicleView(car.id, car.brand, car.model, car.manufactureYear, car.dailyPrice, car.category,
            car.transmission, car.fuelType, car.seats, car.location, car.description, car.status,
            images.stream().map(i -> new Image(i.id, i.url, i.mimeType, i.sizeBytes, i.primaryImage)).toList());
    }

    private void apply(Vehicle car, Input input) {
        if (input.manufactureYear() > dates.today().getYear() + 1) throw ApiException.bad("Check the manufacturing year");
        car.brand = input.brand().strip();
        car.model = input.model().strip();
        car.manufactureYear = input.manufactureYear();
        car.dailyPrice = input.dailyPrice();
        car.category = input.category().strip();
        car.transmission = input.transmission().strip();
        car.fuelType = input.fuelType().strip();
        car.seats = input.seats();
        car.location = input.location().strip();
        car.description = input.description().strip();
    }

    private static boolean has(String value) { return value != null && !value.isBlank(); }
    static String escape(String value) {
        return value.strip().toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
    private static void exact(StringBuilder where, Map<String, Object> params, String key, String value) {
        if (has(value)) add(where, params, "lower(c." + key + ") = :" + key, key, value.strip().toLowerCase(Locale.ROOT));
    }
    private static void add(StringBuilder where, Map<String, Object> params, String fragment, String key, Object value) {
        where.append(" and ").append(fragment);
        params.put(key, value);
    }
}
