package com.autoops.service;

import com.autoops.constants.ResourceType;
import com.autoops.exception.ValidationException;
import com.autoops.monitoring.HttpProbe;
import org.springframework.stereotype.Service;

@Service
public class ResourceValidationService {
    private final HttpProbe probe;

    public ResourceValidationService(HttpProbe probe) {
        this.probe = probe;
    }

    public void validateCreate(ResourceType type, String url) {
        if (type == null) {
            throw new ValidationException("Resource type is required");
        }
        probe.validateTarget(url);
    }
}
