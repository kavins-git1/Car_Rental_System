package com.carrental.controller;

import com.carrental.dto.car.CarDtos.Page;
import com.carrental.dto.payment.PaymentDtos.*;
import com.carrental.enums.States.Payment;
import com.carrental.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import static com.carrental.controller.AuthController.actor;

@RestController
@RequestMapping("/api")
public class PaymentController {
    private final PaymentService payments;
    public PaymentController(PaymentService payments) { this.payments = payments; }

    @PostMapping("/payments/create-order")
    Order order(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateOrder body) {
        return payments.order(actor(jwt), body.bookingId());
    }

    @PostMapping("/payments/verify")
    View verify(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Verify body) { return payments.verify(actor(jwt), body); }

    @PostMapping("/payments/webhook")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void webhook(@RequestBody byte[] body, @RequestHeader("X-Razorpay-Signature") String signature,
                 @RequestHeader("X-Razorpay-Event-Id") String eventId) {
        payments.webhook(body, signature, eventId);
    }

    @GetMapping("/payments/{id}")
    View get(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) { return payments.get(actor(jwt), id); }

    @GetMapping("/admin/payments")
    Page<View> list(@RequestParam(required=false) Payment status, @RequestParam(defaultValue="0") int page,
                    @RequestParam(defaultValue="12") int size) {
        return payments.list(status, page, size);
    }
}
