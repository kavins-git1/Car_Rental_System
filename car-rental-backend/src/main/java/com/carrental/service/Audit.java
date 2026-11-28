package com.carrental.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class Audit {
    private final JdbcTemplate jdbc;

    public Audit(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public void record(long actor, String action, long target) {
        record(Long.toString(actor), action, target);
    }

    public void record(String actor, String action, long target) {
        jdbc.update("INSERT INTO audit_log(actor, action, target_id, created_at) VALUES (?, ?, ?, CURRENT_TIMESTAMP)",
            actor, action, target);
    }
}
