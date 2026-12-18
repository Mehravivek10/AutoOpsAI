package com.autoops.security;

import com.autoops.repository.UserRepository;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

@Component
public class SessionAuthenticator {
    private final JwtUtils jwtUtils;
    private final UserRepository users;

    public SessionAuthenticator(JwtUtils jwtUtils, UserRepository users) {
        this.jwtUtils = jwtUtils;
        this.users = users;
    }

    public Optional<UsernamePasswordAuthenticationToken> authenticate(String authorization) {
        return jwtUtils.readBearer(authorization)
                .filter(session -> session.expiresAt().isAfter(Instant.now()))
                .flatMap(session -> users.findByUsername(session.username())
                        .filter(user -> user.isEnabled() && session.sessionId().equals(user.getSessionId()))
                        .map(user -> UsernamePasswordAuthenticationToken.authenticated(user.getUsername(), session,
                                AuthorityUtils.commaSeparatedStringToAuthorityList(user.getRoles() == null ? "" : user.getRoles()))));
    }

    public boolean isActive(UsernamePasswordAuthenticationToken authentication) {
        var session = (JwtUtils.AccessSession) authentication.getCredentials();
        return session.expiresAt().isAfter(Instant.now())
                && users.findByUsername(session.username())
                        .filter(user -> user.isEnabled() && session.sessionId().equals(user.getSessionId()))
                        .map(user -> AuthorityUtils.commaSeparatedStringToAuthorityList(user.getRoles() == null ? "" : user.getRoles()).stream()
                                .anyMatch(authority -> authority.getAuthority().equals("ROLE_USER")))
                        .orElse(false);
    }
}
