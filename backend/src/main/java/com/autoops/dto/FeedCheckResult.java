package com.autoops.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record FeedCheckResult(
        Instant observedAt, int httpStatus, long latencyMs, boolean reachable,
        String sourceFreshness, Instant sourceAt, Long sourceAgeSeconds, String fieldStatus,
        List<Issue> issues, Map<String, Double> numericValues) {

    public boolean passed() {
        return issues.isEmpty();
    }

    public record Issue(String code, String path, String message) {}
    public record View(State state, List<Transition> history) {}
    public record State(FeedCheckResult latest, UUID incidentId, Instant openedAt, Instant lastGoodAt,
                        Map<String, Double> lastGoodValues) {}
    public record Transition(UUID id, UUID incidentId, String change, Instant observedAt, int httpStatus, long latencyMs,
                             Instant sourceAt, List<Issue> issues) {}
}
