package com.carrental.controller;

import com.carrental.dto.booking.BookingDtos.*;
import com.carrental.dto.car.CarDtos.Page;
import com.carrental.service.BookingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import static com.carrental.controller.AuthController.actor;

@RestController
@RequestMapping("/api")
public class BookingController {
    private final BookingService bookings;
    public BookingController(BookingService bookings) { this.bookings = bookings; }

    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    View create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Create body) { return bookings.create(actor(jwt), body); }

    @GetMapping("/bookings/my")
    Page<View> my(@AuthenticationPrincipal Jwt jwt, @ModelAttribute Filters filter) { return bookings.list(actor(jwt), filter); }

    @GetMapping("/bookings/{id}")
    View get(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) { return bookings.get(actor(jwt), id, false); }

    @PatchMapping("/bookings/{id}/cancel")
    View cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) { return bookings.cancel(actor(jwt), id); }

    @GetMapping("/admin/bookings")
    Page<View> adminList(@ModelAttribute Filters filter) { return bookings.list(null, filter); }

    @GetMapping("/admin/bookings/{id}")
    View adminGet(@PathVariable long id) { return bookings.get(0, id, true); }

    @PatchMapping("/admin/bookings/{id}/status")
    View status(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Status body) {
        return bookings.adminStatus(actor(jwt), id, body.status());
    }
}
