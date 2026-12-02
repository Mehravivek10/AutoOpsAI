package com.autoops.service;

import com.autoops.dto.AuthDTOs;
import com.autoops.entity.RefreshToken;
import com.autoops.entity.User;
import com.autoops.exception.UnauthorizedException;
import com.autoops.repository.RefreshTokenRepository;
import com.autoops.repository.UserRepository;
import com.autoops.security.JwtUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final long refreshExpirationMs;

    public AuthService(UserRepository userRepository, RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder, JwtUtils jwtUtils,
                       @Value("${jwt.refresh-expiration-ms}") long refreshExpirationMs) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtils = jwtUtils;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    @Transactional
    public AuthDTOs.AuthResponse register(AuthDTOs.RegisterRequest req) {
        if (userRepository.findByUsername(req.getUsername()).isPresent()) {
            throw new com.autoops.exception.ValidationException("Username already exists");
        }
        User user = new User();
        user.setUsername(req.getUsername());
        user.setPassword(passwordEncoder.encode(req.getPassword()));
        user.setRoles("ROLE_USER");
        User saved = userRepository.save(user);
        return createSession(saved);
    }

    @Transactional
    public AuthDTOs.AuthResponse login(AuthDTOs.LoginRequest req) {
        User user = userRepository.findByUsername(req.getUsername())
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials"));
        if (!passwordEncoder.matches(req.getPassword(), user.getPassword())) {
            throw new UnauthorizedException("Invalid credentials");
        }
        return createSession(user);
    }

    private AuthDTOs.AuthResponse createSession(User user) {
        refreshTokenRepository.deleteByUser(user);
        String refreshToken = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        RefreshToken rt = new RefreshToken();
        rt.setToken(hash(refreshToken));
        rt.setUser(user);
        rt.setExpiry(Instant.now().plusMillis(refreshExpirationMs));
        refreshTokenRepository.save(rt);
        return new AuthDTOs.AuthResponse(jwtUtils.generateToken(user.getUsername()), refreshToken);
    }

    @Transactional
    public AuthDTOs.TokenRefreshResponse refreshAccessToken(String refreshToken) {
        RefreshToken rt = refreshTokenRepository.findByToken(hash(refreshToken))
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));
        Instant now = Instant.now();
        if (rt.getRevokedAt() != null) throw new UnauthorizedException("Refresh token revoked");
        if (rt.getExpiry().isBefore(now)) throw new UnauthorizedException("Refresh token expired");

        rt.setRevokedAt(now);
        String replacement = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        rt.setReplacedBy(hash(replacement).substring(0, 64));
        refreshTokenRepository.save(rt);

        RefreshToken next = new RefreshToken();
        next.setToken(hash(replacement));
        next.setUser(rt.getUser());
        next.setExpiry(now.plusMillis(refreshExpirationMs));
        refreshTokenRepository.save(next);

        return new AuthDTOs.TokenRefreshResponse(jwtUtils.generateToken(rt.getUser().getUsername()), replacement);
    }

    @Transactional
    public void logout(String refreshToken) {
        refreshTokenRepository.findByToken(hash(refreshToken)).ifPresent(token -> {
            token.setRevokedAt(Instant.now());
            refreshTokenRepository.save(token);
        });
    }

    private String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to hash refresh token", ex);
        }
    }
}