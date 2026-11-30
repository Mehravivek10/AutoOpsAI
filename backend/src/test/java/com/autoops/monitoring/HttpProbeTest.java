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
    void rejectsUnsupportedScheme() {
        assertThrows(ValidationException.class,
                () -> HttpProbe.validateTarget("ftp://example.com/file"));
    }
}

