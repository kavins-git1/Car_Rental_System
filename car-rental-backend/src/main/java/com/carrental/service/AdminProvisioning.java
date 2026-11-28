package com.carrental.service;

import com.carrental.entity.User;
import com.carrental.enums.States.Account;
import com.carrental.enums.States.Role;
import com.carrental.exception.ApiException;
import com.carrental.repository.Store;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminProvisioning {
    private final Store store;
    private final AuthService auth;
    private final Audit audit;
    private final JdbcTemplate jdbc;

    public AdminProvisioning(Store store, AuthService auth, Audit audit, JdbcTemplate jdbc) {
        this.store = store;
        this.auth = auth;
        this.audit = audit;
        this.jdbc = jdbc;
    }

    @Transactional
    public void bootstrap(String email, String password) {
        if (password.isBlank()) return;
        if (email.isBlank()) throw new IllegalStateException("A bootstrap email is required");
        Boolean consumed = jdbc.queryForObject("SELECT consumed FROM bootstrap_lock WHERE id = 1 FOR UPDATE", Boolean.class);
        if (Boolean.TRUE.equals(consumed)) return;
        var user = auth.create("Company Admin", email, password, Role.ADMIN);
        jdbc.update("UPDATE bootstrap_lock SET consumed = TRUE WHERE id = 1");
        audit.record("deployment", "BOOTSTRAP_ADMIN", user.id);
    }

    @Transactional
    public boolean setAdmin(String email, boolean grant) {
        var id = store.first(Long.class, "select u.id from User u where u.email = :email",
            Map.of("email", email.strip().toLowerCase(Locale.ROOT)))
            .orElseThrow(() -> ApiException.bad("No account matches that email"));
        var user = store.lock(User.class, id);
        if (user.role == Role.DEVELOPER) throw ApiException.bad("Use a dedicated customer account for admin provisioning");
        if (grant && user.status != Account.ACTIVE) throw ApiException.bad("Only active accounts can receive admin access");
        Role target = grant ? Role.ADMIN : Role.CUSTOMER;
        if (user.role == target) return false;

        user.role = target;
        auth.revokeUser(id);
        audit.record("local-operator", grant ? "ADMIN_ACCESS_GRANTED" : "ADMIN_ACCESS_REVOKED", id);
        return true;
    }
}
