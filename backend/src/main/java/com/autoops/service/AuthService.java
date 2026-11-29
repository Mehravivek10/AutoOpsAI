package com.autoops.service;

import com.autoops.dto.AuthDTOs;
import com.autoops.entity.RefreshToken;
import com.autoops.entity.User;
import com.autoops.repository.RefreshTokenRepository;
import com.autoops.repository.UserRepository;
import com.autoops.security.JwtUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final long refreshExpirationMs;

    public AuthService(UserRepository userRepository, RefreshTokenRepository refreshTokenRepository, PasswordEncoder passwordEncoder, JwtUtils jwtUtils, @Value("${jwt.refresh-expiration-ms}") long refreshExpirationMs) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtils = jwtUtils;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    public AuthDTOs.AuthResponse register(AuthDTOs.RegisterRequest req) {
        if (userRepository.findByUsername(req.getUsername()).isPresent()) {
            throw new RuntimeException("Username already exists");
        }
        User user = new User();
        user.setUsername(req.getUsername());
        user.setPassword(passwordEncoder.encode(req.getPassword()));
        user.setRoles("ROLE_USER");
        User saved = userRepository.save(user);
        String accessToken = jwtUtils.generateToken(saved.getUsername());
        String refreshToken = createRefreshToken(saved);
        return new AuthDTOs.AuthResponse(accessToken, refreshToken);
    }

    public AuthDTOs.AuthResponse login(AuthDTOs.LoginRequest req) {
        User user = userRepository.findByUsername(req.getUsername()).orElseThrow(() -> new RuntimeException("Invalid credentials"));
        if (!passwordEncoder.matches(req.getPassword(), user.getPassword())) {
            throw new RuntimeException("Invalid credentials");
        }
        String accessToken = jwtUtils.generateToken(user.getUsername());
        String refreshToken = createRefreshToken(user);
        return new AuthDTOs.AuthResponse(accessToken, refreshToken);
    }

    private String createRefreshToken(User user) {
        // remove existing refresh tokens for user
        refreshTokenRepository.deleteByUser(user);
        RefreshToken rt = new RefreshToken();
        rt.setToken(UUID.randomUUID().toString());
        rt.setUser(user);
        rt.setExpiry(Instant.now().plusMillis(refreshExpirationMs));
        RefreshToken saved = refreshTokenRepository.save(rt);
        return saved.getToken();
    }

    public String refreshAccessToken(String refreshToken) {
        RefreshToken rt = refreshTokenRepository.findByToken(refreshToken).orElseThrow(() -> new RuntimeException("Invalid refresh token"));
        if (rt.getExpiry().isBefore(Instant.now())) {
            refreshTokenRepository.delete(rt);
            throw new RuntimeException("Refresh token expired");
        }
        return jwtUtils.generateToken(rt.getUser().getUsername());
    }

    public void logout(String refreshToken) {
        refreshTokenRepository.findByToken(refreshToken).ifPresent(refreshTokenRepository::delete);
    }
}

