package com.autoops.security;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.JWTVerifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Component
public class JwtUtils {

    private static final String ISSUER = "autoops";
    private final Algorithm algorithm;
    private final JWTVerifier verifier;
    private final long expirationMs;

    public JwtUtils(@Value("${jwt.secret}") String secret, @Value("${jwt.expiration-ms}") long expirationMs) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        if (secret.isBlank()) {
            key = new SecureRandom().generateSeed(32);
        } else if (key.length < 32) {
            throw new IllegalArgumentException("JWT_SECRET must contain at least 32 bytes");
        }
        if (expirationMs < 1000) {
            throw new IllegalArgumentException("Access token lifetime must be at least one second");
        }
        this.algorithm = Algorithm.HMAC256(key);
        this.verifier = JWT.require(algorithm).withIssuer(ISSUER)
                .withClaimPresence("sub").withClaimPresence("exp").withClaimPresence("sid").build();
        this.expirationMs = expirationMs;
    }

    public String generateToken(String username, UUID sessionId, Instant sessionExpiresAt) {
        Instant now = Instant.now();
        Instant accessExpiresAt = now.plusMillis(expirationMs);
        if (sessionExpiresAt.isBefore(accessExpiresAt)) {
            accessExpiresAt = sessionExpiresAt;
        }
        return JWT.create()
                .withIssuer(ISSUER)
                .withSubject(username)
                .withClaim("sid", sessionId.toString())
                .withIssuedAt(now)
                .withExpiresAt(accessExpiresAt)
                .sign(algorithm);
    }

    public Optional<AccessSession> readBearer(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return Optional.empty();
        }

        try {
            var token = verifier.verify(authorization.substring(7));
            return Optional.of(new AccessSession(token.getSubject(),
                    UUID.fromString(token.getClaim("sid").asString()), token.getExpiresAtAsInstant()));
        } catch (JWTVerificationException | IllegalArgumentException | NullPointerException ex) {
            return Optional.empty();
        }
    }

    public record AccessSession(String username, UUID sessionId, Instant expiresAt) {}
}
