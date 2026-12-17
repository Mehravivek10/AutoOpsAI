package com.autoops.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Service
public class AuthRateLimiter {
    private final JdbcTemplate jdbc;

    public AuthRateLimiter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public boolean acquire(String bucket, int limit, Duration window) {
        // The conditional write serializes attempts for the same bucket across app instances.
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        OffsetDateTime nextExpiry = now.plus(window);
        jdbc.update("""
                INSERT INTO auth_rate_windows (bucket, attempts, expires_at) VALUES (?, 0, ?)
                ON CONFLICT DO NOTHING
                """, bucket, nextExpiry);
        return jdbc.update("""
                UPDATE auth_rate_windows
                SET attempts = CASE WHEN expires_at <= ? THEN 1 ELSE attempts + 1 END,
                    expires_at = CASE WHEN expires_at <= ? THEN ? ELSE expires_at END
                WHERE bucket = ? AND (expires_at <= ? OR attempts < ?)
                """, now, now, nextExpiry, bucket, now, limit) == 1;
    }
}
