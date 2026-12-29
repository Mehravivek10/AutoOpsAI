package com.autoops.monitoring;

import com.autoops.exception.ValidationException;
import org.apache.hc.core5.net.InetAddressUtils;
import org.springframework.security.web.util.matcher.IpAddressMatcher;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

final class OutboundTargets {
    private static final IpAddressMatcher GLOBAL_IPV6 = new IpAddressMatcher("2000::/3");
    private static final List<IpAddressMatcher> SPECIAL_NETWORKS = List.of(
            "0.0.0.0/8", "10.0.0.0/8", "100.64.0.0/10", "127.0.0.0/8", "169.254.0.0/16",
            "168.63.129.16/32", "172.16.0.0/12", "192.0.0.0/24", "192.0.2.0/24", "192.88.99.0/24", "192.168.0.0/16",
            "198.18.0.0/15", "198.51.100.0/24", "203.0.113.0/24", "224.0.0.0/3",
            "2001::/23", "2001:db8::/32", "2002::/16", "3fff::/20"
    ).stream().map(IpAddressMatcher::new).toList();

    private final Set<String> allowedHosts;
    private final boolean resolveHostnames;

    OutboundTargets(String allowedHosts, boolean resolveHostnames) {
        this.resolveHostnames = resolveHostnames;
        this.allowedHosts = Arrays.stream(allowedHosts.split(","))
                .map(String::trim).filter(host -> !host.isEmpty())
                .map(OutboundTargets::normalizeHost).collect(Collectors.toUnmodifiableSet());
    }

    URI validate(String value) {
        if (value == null || value.isBlank() || value.length() > 8192) {
            throw new ValidationException("Invalid resource URL");
        }
        URI target;
        try {
            target = URI.create(value);
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("Invalid resource URL");
        }
        int allowedPort = switch (target.getScheme() == null ? "" : target.getScheme().toLowerCase(Locale.ROOT)) {
            case "http" -> 80;
            case "https" -> 443;
            default -> throw new ValidationException("Resource URL must use http or https");
        };
        String host = target.getHost();
        if (host == null || host.contains("%") || target.getRawUserInfo() != null || target.getRawFragment() != null) {
            throw new ValidationException("Resource URL must contain a host and cannot include credentials or a fragment");
        }
        if (target.getPort() != -1 && target.getPort() != allowedPort) {
            throw new ValidationException("Monitoring only supports HTTP port 80 and HTTPS port 443");
        }
        String normalized = normalizeHost(host);
        if (normalized.endsWith(".home.arpa") || normalized.endsWith(".svc") || normalized.endsWith(".intranet")
                || normalized.endsWith(".internal") || normalized.endsWith(".local") || normalized.endsWith(".localhost")
                || normalized.equals("localhost") || normalized.matches("[0-9.]+") && !InetAddressUtils.isIPv4(host)) {
            throw new ValidationException("Monitoring requires a public address");
        }
        if (!allowedHosts.isEmpty() && !allowedHosts.contains(normalizeHost(host))) {
            throw new ValidationException("This monitoring host is not on the configured allowlist");
        }
        // In isolated deployments the egress proxy performs and validates the DNS lookup.
        if (resolveHostnames || InetAddressUtils.isIPv4(host) || host.startsWith("[")) {
            try {
                resolvePublic(host);
            } catch (UnknownHostException ex) {
                throw new ValidationException("Monitoring host did not resolve to a permitted public address");
            }
        } else if (!normalizeHost(host).contains(".") || normalizeHost(host).endsWith(".localhost")) {
            throw new ValidationException("Monitoring requires a public hostname");
        }
        return target;
    }

    static InetAddress[] resolvePublic(String host) throws UnknownHostException {
        return checkedAddresses(InetAddress.getAllByName(host));
    }

    // Used both at admission and by HttpClient at connection time. Reject a mixed answer in full.
    static InetAddress[] checkedAddresses(InetAddress[] addresses) throws UnknownHostException {
        if (addresses.length == 0) throw new UnknownHostException("Empty DNS response");
        for (InetAddress address : addresses) {
            if (!isPublic(address)) {
                throw new UnknownHostException("Private or special-use monitoring address");
            }
        }
        return addresses;
    }

    static boolean isPublic(InetAddress address) {
        String ip = address.getHostAddress();
        return (!(address instanceof Inet6Address) || GLOBAL_IPV6.matches(ip))
                && SPECIAL_NETWORKS.stream().noneMatch(range -> range.matches(ip));
    }

    private static String normalizeHost(String host) {
        String normalized = host.toLowerCase(Locale.ROOT);
        return normalized.endsWith(".") ? normalized.substring(0, normalized.length() - 1) : normalized;
    }
}
