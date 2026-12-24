package com.autoops.dto;

import com.autoops.constants.ResourceType;
import com.autoops.exception.ValidationException;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;

public record FeedChecks(Freshness freshness, List<FieldRule> fields) {
    public static final int MAX_FIELDS = 12;
    private static final Pattern POINTER = Pattern.compile("/(?:[^~\\p{Cntrl}]|~[01])*");

    public record Freshness(String path, Integer maxAgeSeconds) {}
    public record FieldRule(String path, FieldType type, BigDecimal min, BigDecimal max) {}
    public enum FieldType { NUMBER, STRING, BOOLEAN, OBJECT, ARRAY }

    public static FeedChecks validate(FeedChecks checks, ResourceType resourceType) {
        if (checks == null) return null;
        var freshness = checks.freshness();
        var fields = checks.fields() == null ? List.<FieldRule>of() : checks.fields();
        if (freshness == null && fields.isEmpty()) return null;
        if (resourceType != ResourceType.API) {
            throw new ValidationException("Feed checks require an API resource");
        }
        if (freshness != null) {
            validatePath(freshness.path());
            if (freshness.maxAgeSeconds() == null || freshness.maxAgeSeconds() < 1
                    || freshness.maxAgeSeconds() > 31_536_000) {
                throw new ValidationException("Maximum source age must be between 1 and 31536000 seconds");
            }
        }
        if (fields.size() > MAX_FIELDS) {
            throw new ValidationException("Configure up to " + MAX_FIELDS + " field rules");
        }
        var paths = new HashSet<String>();
        for (var field : fields) {
            if (field == null || field.type() == null) throw new ValidationException("Select a type for each field");
            validatePath(field.path());
            if (!paths.add(field.path())) throw new ValidationException("Each field path must be unique");
            if (field.min() != null || field.max() != null) {
                if (field.type() != FieldType.NUMBER || invalidBound(field.min()) || invalidBound(field.max())
                        || (field.min() != null && field.max() != null && field.min().compareTo(field.max()) > 0)) {
                    throw new ValidationException("Use finite numeric bounds with a minimum at or below the maximum");
                }
            }
        }
        return new FeedChecks(freshness, List.copyOf(fields));
    }

    private static boolean invalidBound(BigDecimal bound) {
        return bound != null && (!Double.isFinite(bound.doubleValue()) || Math.abs((long) bound.scale()) > 324);
    }

    private static void validatePath(String path) {
        if (path == null || path.length() > 160 || !POINTER.matcher(path).matches()) {
            throw new ValidationException("Enter a JSON Pointer such as /current/time for each check");
        }
    }
}
