package com.autoops.monitoring;

import com.autoops.exception.ValidationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HttpProbeTest {
    private static final HttpProbe probe = new HttpProbe("", "");

    @AfterAll
    static void closeProbe() throws Exception {
        probe.close();
    }

    @Test
    void acceptsPublicHttpUrl() {
        assertDoesNotThrow(() -> probe.validateTarget("https://example.com/health"));
    }

    @Test
    void rejectsLoopbackUrl() {
        assertThrows(ValidationException.class,
                () -> probe.validateTarget("http://127.0.0.1/health"));
    }

    @Test
    void rejectsPrivateIpv4Addresses() {
        assertThrows(ValidationException.class,
                () -> probe.validateTarget("http://10.0.0.1/"));
        assertThrows(ValidationException.class,
                () -> probe.validateTarget("http://172.16.0.1/"));
        assertThrows(ValidationException.class,
                () -> probe.validateTarget("http://192.168.1.1/"));
    }

    @Test
    void rejectsIpv6UniqueLocalAddresses() {
        assertThrows(ValidationException.class, () -> probe.validateTarget("http://[fd00::1]/"));
    }

    @Test
    void rejectsPrivateIpv4Addresses() {
        assertThrows(ValidationException.class,
                () -> HttpProbe.validateTarget("http://10.0.0.1/"));
        assertThrows(ValidationException.class,
                () -> HttpProbe.validateTarget("http://172.16.0.1/"));
        assertThrows(ValidationException.class,
                () -> HttpProbe.validateTarget("http://192.168.1.1/"));
    }

    @Test
    void rejectsIpv6UniqueLocalAddresses() {
        ValidationException exception = assertThrows(ValidationException.class,
                () -> HttpProbe.validateTarget("http://[fd00::1]/"));
        org.junit.jupiter.api.Assertions.assertEquals(
                "Private or local network targets are not allowed", exception.getMessage());
    }

    @Test
    void rejectsUnsupportedScheme() {
        assertThrows(ValidationException.class,
                () -> probe.validateTarget("ftp://example.com/file"));
    }

    @Test
    void blocksSpecialNetworksAndDisallowedPorts() {
        for (String url : java.util.List.of("http://100.100.100.200/", "http://169.254.169.254/",
                "http://192.0.2.1/", "http://[64:ff9b::a00:1]/", "http://[2001:db8::1]/",
                "https://example.com:8443/", "http://secret@example.com/")) {
            assertThrows(ValidationException.class, () -> probe.validateTarget(url));
            org.junit.jupiter.api.Assertions.assertFalse(probe.probe(url, true).success());
        }
    }

    @Test
    void allowlistRequiresAnExactHost() throws Exception {
        try (HttpProbe restricted = new HttpProbe("EXAMPLE.com", "")) {
            assertDoesNotThrow(() -> restricted.validateTarget("https://example.com/"));
            assertThrows(ValidationException.class, () -> restricted.validateTarget("https://other.example.com/"));
        }
    }
}
