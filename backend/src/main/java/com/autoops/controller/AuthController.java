package com.autoops.controller;

import com.autoops.dto.AuthDTOs;
import com.autoops.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthDTOs.AuthResponse> register(@RequestBody AuthDTOs.RegisterRequest req) {
        return ResponseEntity.ok(authService.register(req));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthDTOs.AuthResponse> login(@RequestBody AuthDTOs.LoginRequest req) {
        return ResponseEntity.ok(authService.login(req));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthDTOs.TokenRefreshResponse> refresh(@RequestBody AuthDTOs.TokenRefreshRequest req) {
        String token = authService.refreshAccessToken(req.getRefreshToken());
        return ResponseEntity.ok(new AuthDTOs.TokenRefreshResponse(token));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody AuthDTOs.TokenRefreshRequest req) {
        authService.logout(req.getRefreshToken());
        return ResponseEntity.noContent().build();
    }
}

