package com.autoops.service;

import com.autoops.dto.AuthDTOs;
import com.autoops.entity.RefreshToken;
import com.autoops.entity.User;
import com.autoops.exception.UnauthorizedException;
import com.autoops.exception.ValidationException;
import com.autoops.organization.OrganizationService;
import com.autoops.repository.RefreshTokenRepository;
import com.autoops.repository.UserRepository;
import com.autoops.security.JwtUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

@Service
public class AuthService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder TOKEN_ENCODER = Base64.getUrlEncoder().withoutPadding();

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtUtils jwtUtils;
    private final JdbcTemplate jdbc;
    private final OrganizationService organizations;
    private final long refreshExpirationMs;

    public AuthService(UserRepository users, RefreshTokenRepository refreshTokens,
                       PasswordEncoder passwordEncoder, AuthenticationManager authenticationManager, JwtUtils jwtUtils,
                       JdbcTemplate jdbc, OrganizationService organizations,
                       @Value("${jwt.refresh-expiration-ms}") long refreshExpirationMs) {
        if (refreshExpirationMs < 1000) {
            throw new IllegalArgumentException("Refresh token lifetime must be at least one second");
        }
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtUtils = jwtUtils;
        this.jdbc = jdbc;
        this.organizations = organizations;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    @Transactional
    public IssuedSession register(AuthDTOs.RegisterRequest request) {
        if (passwordTooLong(request.password())) {
            throw new ValidationException("Password must contain at most 72 UTF-8 bytes");
        }
        redeemInvitation(request);
        User user = new User();
        user.setUsername(request.username());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRoles("ROLE_USER");
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already exists", ex);
        }
        organizations.createPersonal(user.getId());
        return startSession(user);
    }

    private void redeemInvitation(AuthDTOs.RegisterRequest request) {
        String code = request.invitationCode();
        if (code == null || !code.matches("[0-9a-f]{64}")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A valid invitation is required");
        }
        int redeemed = jdbc.update("""
                UPDATE beta_invitations SET redeemed_at = CURRENT_TIMESTAMP
                WHERE token_digest = ? AND username = ? AND redeemed_at IS NULL
                  AND expires_at > CURRENT_TIMESTAMP
                """, hash(code), request.username());
        if (redeemed != 1) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A valid invitation is required");
        }
    }

    @Transactional
    public IssuedSession login(AuthDTOs.LoginRequest request) {
        if (passwordTooLong(request.password())) {
            throw new UnauthorizedException("Invalid credentials");
        }
        var account = users.lockByUsername(request.username());
        try {
            authenticationManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(
                    request.username(), request.password()));
        } catch (AuthenticationException ex) {
            throw new UnauthorizedException("Invalid credentials");
        }
        User user = account.filter(User::isEnabled)
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials"));
        return startSession(user);
    }

    private IssuedSession startSession(User user) {
        refreshTokens.deleteByUser(user);
        user.setSessionId(UUID.randomUUID());
        return issue(user, Instant.now().plusMillis(refreshExpirationMs));
    }

    @Transactional
    public IssuedSession refreshAccessToken(String refreshToken) {
        if (refreshToken == null) {
            throw invalidRefresh();
        }
        String tokenHash = hash(refreshToken);
        User user = refreshTokens.findUsernameByToken(tokenHash).flatMap(users::lockByUsername)
                .filter(account -> account.isEnabled() && account.getSessionId() != null)
                .orElseThrow(AuthService::invalidRefresh);

        // Read the token only after locking the account so login, refresh and logout serialize.
        Instant now = Instant.now();
        RefreshToken current = refreshTokens.findByToken(tokenHash)
                .filter(token -> token.getRevokedAt() == null && token.getExpiry().isAfter(now))
                .orElseThrow(AuthService::invalidRefresh);
        IssuedSession replacement = issue(user, current.getExpiry());
        current.setRevokedAt(now);
        current.setReplacedBy(hash(replacement.refreshToken()));
        return replacement;
    }

    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken == null) {
            return;
        }
        String tokenHash = hash(refreshToken);
        refreshTokens.findUsernameByToken(tokenHash).flatMap(users::lockByUsername).ifPresent(user -> {
            // Recheck after the lock in case a new sign-in already replaced this session.
            if (refreshTokens.findByToken(tokenHash).isPresent()) {
                user.setSessionId(null);
                refreshTokens.deleteByUser(user);
            }
        });
    }

    private IssuedSession issue(User user, Instant expiresAt) {
        byte[] secret = new byte[32];
        RANDOM.nextBytes(secret);
        String refreshToken = TOKEN_ENCODER.encodeToString(secret);
        RefreshToken token = new RefreshToken();
        token.setToken(hash(refreshToken));
        token.setUser(user);
        token.setExpiry(expiresAt);
        refreshTokens.save(token);
        return new IssuedSession(new AuthDTOs.AccessResponse(
                jwtUtils.generateToken(user.getUsername(), user.getSessionId(), expiresAt), user.getUsername()),
                refreshToken, expiresAt);
    }

    private static UnauthorizedException invalidRefresh() {
        return new UnauthorizedException("Invalid refresh token");
    }

    private static boolean passwordTooLong(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > 72;
    }

    private static String hash(String value) {
        try {
            return TOKEN_ENCODER.encodeToString(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    public record IssuedSession(AuthDTOs.AccessResponse access, String refreshToken, Instant expiresAt) {}
}
