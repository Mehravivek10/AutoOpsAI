package com.autoops.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.hc.core5.net.InetAddressUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.InetAddress;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;

public class AuthRateLimitFilter extends OncePerRequestFilter {
    private static final PathPatternRequestMatcher LOGIN = PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.POST, "/api/auth/login");
    private static final PathPatternRequestMatcher REGISTER = PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.POST, "/api/auth/register");

    private final AuthRateLimiter limiter;
    private final Rule login;
    private final Rule register;
    private final IpAddressMatcher trustedProxy;

    public AuthRateLimitFilter(AuthRateLimiter limiter, int loginLimit, Duration loginWindow,
                               int registrationLimit, Duration registrationWindow, String proxyAddress) {
        this.limiter = limiter;
        this.login = new Rule("login", loginLimit, loginWindow);
        this.register = new Rule("register", registrationLimit, registrationWindow);
        if (!proxyAddress.isBlank() && !isIpLiteral(proxyAddress)) {
            throw new IllegalArgumentException("The trusted authentication proxy must be a single IP address");
        }
        this.trustedProxy = proxyAddress.isBlank() ? null : new IpAddressMatcher(proxyAddress);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Rule rule = ruleFor(request);
        if (rule == null || limiter.acquire(rule.endpoint() + ":" + clientKey(request), rule.limit(), rule.window())) {
            chain.doFilter(request, response);
            return;
        }

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(rule.window().toSeconds()));
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"Too many attempts. Try again later.\"}");
    }

    private Rule ruleFor(HttpServletRequest request) {
        if (LOGIN.matches(request)) {
            return login;
        }
        return REGISTER.matches(request) ? register : null;
    }

    private String clientKey(HttpServletRequest request) throws IOException {
        String address = request.getRemoteAddr();
        if (trustedProxy != null && trustedProxy.matches(request)) {
            String forwarded = request.getHeader("X-Real-IP");
            if (forwarded != null && isIpLiteral(forwarded)) {
                address = forwarded;
            }
        }
        byte[] ip = InetAddress.getByName(address).getAddress();
        // A single IPv6 allocation can contain many client addresses.
        byte[] prefix = ip.length == 16 ? Arrays.copyOf(ip, 8) : ip;
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(prefix));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static boolean isIpLiteral(String address) {
        return InetAddressUtils.isIPv4(address) || InetAddressUtils.isIPv6(address);
    }

    private record Rule(String endpoint, int limit, Duration window) {
        Rule {
            if (limit < 1 || window.toSeconds() < 1) {
                throw new IllegalArgumentException("Authentication rate limits need a positive count and window");
            }
        }
    }
}
