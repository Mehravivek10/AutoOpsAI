package com.autoops.security;

import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

final class TestInvitations {
    private TestInvitations() {}

    static String issue(JdbcTemplate jdbc, String username) {
        return issue(jdbc, username, OffsetDateTime.now(ZoneOffset.UTC).plusHours(1));
    }

    static String issue(JdbcTemplate jdbc, String username, OffsetDateTime expiry) {
        String code = (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
        try {
            var hash = MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8));
            jdbc.update("INSERT INTO beta_invitations (token_digest, username, expires_at) VALUES (?, ?, ?)",
                    Base64.getUrlEncoder().withoutPadding().encodeToString(hash), username, expiry);
            return code;
        } catch (NoSuchAlgorithmException ex) {
            throw new AssertionError(ex);
        }
    }
}
