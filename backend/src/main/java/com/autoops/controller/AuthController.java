package com.autoops.controller;

import com.autoops.dto.AuthDTOs;
import com.autoops.security.SecurityConfig;
import com.autoops.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;

@RestController
// Credentialed CORS permits this non-simple header only from configured frontend origins.
@RequestMapping(path = "/api/auth", headers = SecurityConfig.BROWSER_AUTH_HEADER + "=1")
public class AuthController {
    private static final String COOKIE = "autoops_refresh";
    private final AuthService authService;
    private final boolean secureCookie;

    public AuthController(AuthService authService, @Value("${app.auth.secure-cookie}") boolean secureCookie) {
        this.authService = authService;
        this.secureCookie = secureCookie;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthDTOs.AccessResponse> register(@Valid @RequestBody AuthDTOs.RegisterRequest request) {
        return sessionResponse(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthDTOs.AccessResponse> login(@Valid @RequestBody AuthDTOs.LoginRequest request) {
        return sessionResponse(authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthDTOs.AccessResponse> refresh(@CookieValue(name = COOKIE, required = false) String token) {
        return sessionResponse(authService.refreshAccessToken(token));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = COOKIE, required = false) String token) {
        authService.logout(token);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO)).build();
    }

    private ResponseEntity<AuthDTOs.AccessResponse> sessionResponse(AuthService.IssuedSession session) {
        Duration age = Duration.between(Instant.now(), session.expiresAt());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, refreshCookie(session.refreshToken(), age.isNegative() ? Duration.ZERO : age))
                .body(session.access());
    }

    private String refreshCookie(String value, Duration age) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(secureCookie)
                .sameSite("Strict").path("/api/auth").maxAge(age).build().toString();
    }
}
