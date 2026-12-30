package com.autoops.monitoring;

import com.autoops.dto.FeedCheckResult;
import com.autoops.dto.FeedCheckResult.Issue;
import com.autoops.dto.FeedChecks;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

final class FeedCheckEvaluator {
    private static final Duration FUTURE_TOLERANCE = Duration.ofMinutes(5);
    private static final Instant EARLIEST_TIMESTAMP = Instant.parse("0001-01-01T00:00:00Z");
    private static final Instant LATEST_TIMESTAMP = Instant.parse("9999-12-31T23:59:59Z");

    private FeedCheckEvaluator() {}

    static FeedCheckResult evaluate(FeedChecks checks, HttpProbe.ProbeResult poll, JsonNode body) {
        var issues = new ArrayList<Issue>();
        var values = new LinkedHashMap<String, Double>();
        boolean reachable = poll.statusCode() > 0;
        String freshness = checks.freshness() == null ? "NOT_CONFIGURED" : "UNKNOWN";
        String fields = checks.fields().isEmpty() ? "NOT_CONFIGURED" : "UNKNOWN";
        Instant sourceAt = null;
        Long sourceAge = null;

        if (!poll.success() || poll.statusCode() >= 300) {
            String message = !reachable ? "No HTTP response"
                    : poll.error() != null ? "Response body could not be collected"
                    : "Expected a successful HTTP response";
            issues.add(new Issue(!reachable ? "NO_RESPONSE" : "HTTP_RESPONSE", null, message));
        } else if (body == null) {
            issues.add(new Issue("INVALID_JSON", null, "Expected a JSON response body"));
        } else {
            if (checks.freshness() != null) {
                var rule = checks.freshness();
                sourceAt = timestamp(body.at(rule.path()));
                if (sourceAt == null) {
                    issues.add(new Issue("TIMESTAMP_UNKNOWN", rule.path(),
                            "Expected an ISO-8601 timestamp with an offset or Unix seconds"));
                } else {
                    var age = Duration.between(sourceAt, poll.timestamp());
                    if (age.compareTo(FUTURE_TOLERANCE.negated()) < 0) {
                        issues.add(new Issue("FUTURE_TIMESTAMP", rule.path(), "Source timestamp is over five minutes ahead"));
                    } else {
                        sourceAge = Math.max(0, age.getSeconds());
                        freshness = age.compareTo(Duration.ofSeconds(rule.maxAgeSeconds())) > 0 ? "STALE" : "FRESH";
                        if (freshness.equals("STALE")) {
                            issues.add(new Issue("STALE_SOURCE", rule.path(),
                                    "Source timestamp exceeds the " + rule.maxAgeSeconds() + " second age limit"));
                        }
                    }
                }
            }
            if (!checks.fields().isEmpty()) {
                int previousIssueCount = issues.size();
                for (var rule : checks.fields()) checkField(rule, body.at(rule.path()), issues, values);
                fields = issues.size() == previousIssueCount ? "PASS" : "FAIL";
            }
        }

        return new FeedCheckResult(poll.timestamp(), poll.statusCode(), poll.latencyMs(), reachable,
                freshness, sourceAt, sourceAge, fields, List.copyOf(issues), values);
    }

    private static void checkField(FeedChecks.FieldRule rule, JsonNode node, List<Issue> issues,
                                   LinkedHashMap<String, Double> values) {
        if (node.isMissingNode() || node.isNull()) {
            issues.add(new Issue("REQUIRED_FIELD", rule.path(), "Required field is missing or null"));
            return;
        }
        String expected = rule.type().name().toLowerCase(Locale.ROOT);
        String actual = node.getNodeType().name().toLowerCase(Locale.ROOT);
        if (!expected.equals(actual)) {
            issues.add(new Issue("FIELD_TYPE", rule.path(), "Expected " + expected + ", received " + actual));
            return;
        }
        if (rule.type() == FeedChecks.FieldType.NUMBER) {
            double number = node.doubleValue();
            if (!Double.isFinite(number)) {
                issues.add(new Issue("FIELD_RANGE", rule.path(), "Expected a finite numeric value"));
                return;
            }
            var value = node.decimalValue();
            if (rule.min() != null && value.compareTo(rule.min()) < 0) {
                issues.add(new Issue("FIELD_BELOW_MIN", rule.path(), "Value below minimum " + rule.min()));
            } else if (rule.max() != null && value.compareTo(rule.max()) > 0) {
                issues.add(new Issue("FIELD_ABOVE_MAX", rule.path(), "Value above maximum " + rule.max()));
            } else {
                values.put(rule.path(), number);
            }
        }
    }

    private static Instant timestamp(JsonNode node) {
        try {
            Instant parsed;
            if (node.isIntegralNumber() && node.canConvertToLong()) {
                parsed = Instant.ofEpochSecond(node.longValue());
            } else if (node.isTextual() && node.textValue().length() <= 64) {
                parsed = OffsetDateTime.parse(node.textValue()).toInstant();
            } else {
                return null;
            }
            return parsed.isBefore(EARLIEST_TIMESTAMP) || parsed.isAfter(LATEST_TIMESTAMP) ? null : parsed;
        } catch (DateTimeException ignored) {
            return null;
        }
    }
}
