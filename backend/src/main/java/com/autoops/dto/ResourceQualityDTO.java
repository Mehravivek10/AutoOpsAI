package com.autoops.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ResourceQualityDTO(
        UUID resourceId,
        String freshnessStatus,
        Instant lastSuccessfulPollAt,
        long freshnessAgeSeconds,
        long staleAfterSeconds,
        String schemaSignature,
        Instant schemaObservedAt,
        Map<String, String> schema,
        List<SchemaDriftEvent> recentSchemaChanges,
        FeedCheckResult.View feedChecks) {

    public record SchemaDriftEvent(
            UUID id,
            String severity,
            Instant observedAt,
            Map<String, Object> changes) {
    }
}
