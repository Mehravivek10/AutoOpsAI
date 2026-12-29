package com.autoops.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.function.Supplier;

@Component
class MetricsAccess implements AuthorizationManager<RequestAuthorizationContext> {
    private final byte[] expected;
    MetricsAccess(@Value("${app.metrics.token:}") String token) {
        if (!token.isEmpty() && token.length()<32) throw new IllegalArgumentException("Metrics token too short");
        expected=token.isEmpty()?null:("Bearer "+token).getBytes(StandardCharsets.UTF_8);
    }

    @Override public AuthorizationDecision check(Supplier<Authentication> principal, RequestAuthorizationContext context) {
        String supplied=context.getRequest().getHeader("Authorization");
        boolean scrape=expected!=null && supplied!=null &&
                MessageDigest.isEqual(expected,supplied.getBytes(StandardCharsets.UTF_8));
        return new AuthorizationDecision(scrape || principal.get().getAuthorities().stream()
                .anyMatch(a->a.getAuthority().equals("ROLE_OPS")));
    }
}
