package com.autoops.service;

import com.autoops.constants.ResourceType;
import com.autoops.exception.ValidationException;
import org.springframework.stereotype.Service;

import java.net.URI;

@Service
public class ResourceValidationService {

    public void validateCreate(ResourceType type, String url) {
        validateUrl(url);
        if (type == ResourceType.WEBSITE) {
            // website must use http or https
            URI uri = URI.create(url);
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
                throw new ValidationException("Website URL must use http or https");
            }
        }
        if (type == ResourceType.API) {
            // base URL required
            validateUrl(url);
        }
    }

    private void validateUrl(String url) {
        try {
            URI uri = URI.create(url);
            if (uri.getHost() == null) throw new ValidationException("Invalid URL");
        } catch (Exception ex) {
            throw new ValidationException("Invalid URL");
        }
    }
}

