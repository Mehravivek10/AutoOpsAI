package com.autoops.service;

import com.autoops.constants.ResourceType;
import com.autoops.exception.ValidationException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class ResourceValidationServiceTest {

    private static final com.autoops.monitoring.HttpProbe PROBE = new com.autoops.monitoring.HttpProbe("", "");
    private final ResourceValidationService svc = new ResourceValidationService(PROBE);

    @org.junit.jupiter.api.AfterAll
    static void closeProbe() throws Exception {
        PROBE.close();
    }

    @Test
    void validWebsite() {
        svc.validateCreate(ResourceType.WEBSITE, "https://example.com");
    }

    @Test
    void invalidWebsiteScheme() {
        Assertions.assertThrows(ValidationException.class, () -> {
            svc.validateCreate(ResourceType.WEBSITE, "ftp://example.com");
        });
    }

    @Test
    void invalidUrl() {
        Assertions.assertThrows(ValidationException.class, () -> {
            svc.validateCreate(ResourceType.API, "not-a-url");
        });
    }
}

