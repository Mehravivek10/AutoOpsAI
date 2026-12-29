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
        String query = java.net.URI.create(url).getQuery();
        if (query != null) {
            for (String pair : query.split("[&;]")) {
                String key = pair.split("=",2)[0].toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
                if (java.util.Set.of("apikey","token","accesstoken","secret","clientsecret","password",
                        "authorization","signature","xamzsignature","xamzcredential","sas","sig").contains(key)) {
                    throw new ValidationException("Keep credentials out of URLs. Use a protected HTTPS bearer check.");
                }
            }
        }
    }
}
