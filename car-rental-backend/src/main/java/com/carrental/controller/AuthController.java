package com.carrental.controller;

import com.carrental.config.AppSettings;
import com.carrental.dto.auth.AuthDtos.*;
import com.carrental.exception.ApiException;
import com.carrental.security.RequestLimits;
import com.carrental.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Locale;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class AuthController {
    private static final String COOKIE = "rental_refresh";
    private final AuthService auth;
    private final AppSettings settings;
    private final RequestLimits limits;

    public AuthController(AuthService auth, AppSettings settings, RequestLimits limits) {
        this.auth = auth;
        this.settings = settings;
        this.limits = limits;
    }

    @PostMapping("/auth/register")
    ResponseEntity<SessionView> register(@Valid @RequestBody Register body, HttpServletRequest request) {
        protect(request, "register", 8);
        return session(auth.register(body), HttpStatus.CREATED);
    }

    @PostMapping("/auth/login")
    ResponseEntity<SessionView> login(@Valid @RequestBody Login body, HttpServletRequest request) {
        protect(request, "login", 20);
        limits.check("login-account:" + body.email().strip().toLowerCase(Locale.ROOT), 12);
        return session(auth.login(body), HttpStatus.OK);
    }

    @PostMapping("/auth/refresh")
    ResponseEntity<SessionView> refresh(@CookieValue(name=COOKIE, required=false) String raw, HttpServletRequest request) {
        protect(request, "refresh", 40);
        return auth.refresh(raw).map(value -> session(value, HttpStatus.OK))
            .orElseGet(() -> ResponseEntity.status(401).header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build());
    }

    @PostMapping("/auth/logout")
    ResponseEntity<Void> logout(@CookieValue(name=COOKIE, required=false) String raw, HttpServletRequest request) {
        protect(request, "logout", 40);
        auth.logout(raw);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
    }

    @GetMapping("/users/me")
    AccountView me(@AuthenticationPrincipal Jwt jwt) { return auth.me(actor(jwt)); }

    static long actor(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }

    private void protect(HttpServletRequest request, String action, int limit) {
        var origin = request.getHeader("Origin");
        if (!"CarRental".equals(request.getHeader("X-Requested-With"))
            || (origin != null && !settings.frontend().equals(origin))) throw ApiException.denied();
        limits.check(action + ":" + request.getRemoteAddr(), limit);
    }

    private ResponseEntity<SessionView> session(AuthService.Session value, HttpStatus status) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
            .header(HttpHeaders.SET_COOKIE, cookie(value.refresh(), AuthService.REFRESH_AGE)).body(value.view());
    }

    private String cookie(String value, Duration age) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(settings.cookieSecure())
            .sameSite(settings.cookieSameSite()).path("/api/auth").maxAge(age).build().toString();
    }
}
