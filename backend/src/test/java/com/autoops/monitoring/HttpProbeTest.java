package com.autoops.monitoring;

import com.autoops.exception.ValidationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HttpProbeTest {

    @Test
    void acceptsPublicHttpUrl() {
        assertDoesNotThrow(() -> HttpProbe.validateTarget("https://example.com/health"));
    }

    @Test
    void rejectsLoopbackUrl() {
        assertThrows(ValidationException.class,
                () -> HttpProbe.validateTarget("http://127.0.0.1:8080/health"));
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
                () -> HttpProbe.validateTarget("ftp://example.com/file"));
    }
}
