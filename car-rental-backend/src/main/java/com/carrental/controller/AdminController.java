package com.carrental.controller;

import com.carrental.dto.admin.DashboardView;
import com.carrental.dto.auth.AuthDtos.*;
import com.carrental.dto.booking.BookingDtos;
import com.carrental.dto.car.CarDtos.Page;
import com.carrental.enums.States.Role;
import com.carrental.service.AdminService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import static com.carrental.controller.AuthController.actor;

@RestController
@RequestMapping("/api")
public class AdminController {
    private final AdminService admin;
    public AdminController(AdminService admin) { this.admin = admin; }

    @GetMapping("/admin/dashboard")
    DashboardView dashboard() { return admin.dashboard(); }

    @GetMapping("/admin/customers")
    Page<AccountView> customers(@RequestParam(required=false) String q, @RequestParam(defaultValue="0") int page,
                                @RequestParam(defaultValue="12") int size) {
        return admin.accounts(Role.CUSTOMER, q, page, size);
    }

    @GetMapping("/admin/customers/{id}/bookings")
    Page<BookingDtos.View> history(@PathVariable long id, @ModelAttribute BookingDtos.Filters filter) {
        return admin.history(id, filter);
    }

    @PatchMapping("/admin/customers/{id}/status")
    AccountView change(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody ChangeAccount body) {
        return admin.status(actor(jwt), id, body.status());
    }

}
