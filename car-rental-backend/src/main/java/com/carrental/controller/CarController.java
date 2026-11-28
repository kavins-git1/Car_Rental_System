package com.carrental.controller;

import com.carrental.dto.car.CarDtos.*;
import com.carrental.enums.States.Car;
import com.carrental.service.*;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import static com.carrental.controller.AuthController.actor;

@RestController
@RequestMapping("/api")
public class CarController {
    private final CarService cars;
    private final CarImages images;
    public CarController(CarService cars, CarImages images) {
        this.cars = cars;
        this.images = images;
    }

    @GetMapping("/cars") Page<VehicleView> list(@ModelAttribute Filters filters) { return cars.list(filters, false); }
    @GetMapping("/cars/locations") List<String> locations() { return cars.locations(); }
    @GetMapping("/cars/{id}") VehicleView get(@PathVariable long id) { return cars.get(id, false); }
    @GetMapping("/cars/{id}/availability")
    Availability availability(@PathVariable long id, @RequestParam LocalDate pickupDate, @RequestParam LocalDate returnDate) {
        return cars.availability(id, pickupDate, returnDate);
    }

    @GetMapping("/admin/cars") Page<VehicleView> adminList(@ModelAttribute Filters filters) { return cars.list(filters, true); }
    @GetMapping("/admin/cars/{id}") VehicleView adminGet(@PathVariable long id) { return cars.get(id, true); }

    @PostMapping("/admin/cars")
    @ResponseStatus(HttpStatus.CREATED)
    VehicleView create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Input body) { return cars.create(actor(jwt), body); }

    @PutMapping("/admin/cars/{id}")
    VehicleView update(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Input body) {
        return cars.update(actor(jwt), id, body);
    }

    @PatchMapping("/admin/cars/{id}/status")
    VehicleView status(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Status body) {
        return cars.status(actor(jwt), id, body.status());
    }

    @DeleteMapping("/admin/cars/{id}")
    VehicleView archive(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return cars.status(actor(jwt), id, Car.ARCHIVED);
    }

    @PostMapping("/admin/cars/{id}/images")
    VehicleView upload(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestParam List<MultipartFile> files,
                       @RequestParam(defaultValue="-1") int primary) {
        return images.upload(actor(jwt), id, files, primary);
    }

    @PatchMapping("/admin/cars/{id}/images/{image}/primary")
    VehicleView primary(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @PathVariable long image) {
        return images.primary(actor(jwt), id, image);
    }

    @DeleteMapping("/admin/cars/{id}/images/{image}")
    VehicleView remove(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @PathVariable long image) {
        return images.remove(actor(jwt), id, image);
    }
}
