package com.carrental.service;

import com.carrental.dto.auth.AuthDtos.*;
import com.carrental.entity.*;
import com.carrental.enums.States.*;
import com.carrental.exception.ApiException;
import com.carrental.repository.*;
import com.carrental.util.Crypto;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    public static final Duration REFRESH_AGE = Duration.ofDays(7);
    public record Session(SessionView view, String refresh) {}

    private final Store store;
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwt;
    private final JdbcTemplate jdbc;
    private final String dummyHash;

    public AuthService(Store store, UserRepository users, PasswordEncoder passwords, JwtEncoder jwt, JdbcTemplate jdbc) {
        this.store = store;
        this.users = users;
        this.passwords = passwords;
        this.jwt = jwt;
        this.jdbc = jdbc;
        this.dummyHash = passwords.encode(Crypto.token());
    }

    @Transactional
    public Session register(Register input) {
        var user = create(input.name(), input.email(), input.password(), Role.CUSTOMER);
        return issue(user, UUID.randomUUID().toString(), Instant.now().plus(REFRESH_AGE));
    }

    User create(String name, String email, String password, Role role) {
        validatePassword(password);
        var user = new User();
        user.name = name.strip();
        user.email = email.strip().toLowerCase(Locale.ROOT);
        user.passwordHash = passwords.encode(password);
        user.role = role;
        if (users.findByEmail(user.email).isPresent()) throw ApiException.conflict("An account already uses this email");
        return users.saveAndFlush(user);
    }

    @Transactional
    public Session login(Login input) {
        var id = store.first(Long.class, "select u.id from User u where u.email = :email",
            Map.of("email", input.email().strip().toLowerCase(Locale.ROOT)));
        var user = id.map(value -> store.lock(User.class, value)).orElse(null);
        if (input.password().getBytes(StandardCharsets.UTF_8).length > 72
            || !passwords.matches(input.password(), user == null ? dummyHash : user.passwordHash)
            || user == null || user.status != Account.ACTIVE) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Email or password is incorrect");
        }
        return issue(user, UUID.randomUUID().toString(), Instant.now().plus(REFRESH_AGE));
    }

    @Transactional
    public Optional<Session> refresh(String raw) {
        var previous = byToken(raw).orElse(null);
        if (previous == null) return Optional.empty();
        var user = store.lock(User.class, previous.userId);
        Map<String, Object> row = jdbc.queryForMap("SELECT revoked, expires_at FROM refresh_tokens WHERE id = ? FOR UPDATE", previous.id);
        boolean revoked = Boolean.TRUE.equals(row.get("revoked")) || "1".equals(String.valueOf(row.get("revoked")));
        if (revoked || previous.expiresAt.isBefore(Instant.now()) || user.status != Account.ACTIVE) {
            revokeFamily(previous.family);
            return Optional.empty();
        }
        previous.revoked = true;
        return Optional.of(issue(user, previous.family, previous.expiresAt));
    }

    @Transactional
    public void logout(String raw) {
        byToken(raw).ifPresent(token -> {
            store.lock(User.class, token.userId);
            revokeFamily(token.family);
        });
    }

    @Transactional(readOnly = true)
    public AccountView me(long id) { return AccountView.of(store.get(User.class, id)); }

    public void revokeUser(long id) { jdbc.update("UPDATE refresh_tokens SET revoked = TRUE WHERE user_id = ?", id); }

    @Scheduled(fixedDelay = 3600000)
    public void purgeExpiredSessions() {
        jdbc.update("DELETE FROM refresh_tokens WHERE expires_at <= CURRENT_TIMESTAMP");
    }

    private Optional<RefreshToken> byToken(String raw) {
        if (raw == null || raw.length() != 43) return Optional.empty();
        return store.first(RefreshToken.class, "from RefreshToken t where t.tokenHash = :hash",
            Map.of("hash", Crypto.digest(raw)));
    }

    private void revokeFamily(String family) { jdbc.update("UPDATE refresh_tokens SET revoked = TRUE WHERE family = ?", family); }

    private Session issue(User user, String family, Instant expiry) {
        var raw = Crypto.token();
        var token = new RefreshToken();
        token.userId = user.id;
        token.family = family;
        token.expiresAt = expiry;
        token.tokenHash = Crypto.digest(raw);
        store.add(token);
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("car-rental").subject(user.id.toString())
            .issuedAt(now).expiresAt(now.plus(Duration.ofMinutes(10))).claim("sid", family).build();
        var access = jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new Session(new SessionView(access, AccountView.of(user)), raw);
    }

    private static void validatePassword(String password) {
        int size = password.getBytes(StandardCharsets.UTF_8).length;
        if (password.length() < 12 || size > 72) throw ApiException.bad("Use at least 12 characters and at most 72 UTF-8 bytes");
    }
}
