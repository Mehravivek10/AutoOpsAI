package com.autoops.monitoring;

import com.autoops.constants.ResourceType;
import com.autoops.dto.FeedCheckResult;
import com.autoops.dto.FeedChecks;
import com.autoops.exception.ValidationException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FeedCheckEvaluatorTest {
    private static final Instant POLLED_AT = Instant.parse("2026-12-19T12:00:00Z");
    private static final FeedChecks CHECKS = new FeedChecks(new FeedChecks.Freshness("/current/time", 1800),
            List.of(new FeedChecks.FieldRule("/current/humidity", FeedChecks.FieldType.NUMBER, BigDecimal.ZERO,
                    new BigDecimal("100"))));
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void evaluatedFreshnessComesFromThePayloadRatherThanHttpSuccess() throws Exception {
        var stale = evaluate(200, """
                {"current":{"time":"2026-12-19T12:30:00+01:00","humidity":95}}
                """);
        assertThat(stale.sourceFreshness()).isEqualTo("FRESH");
        assertThat(stale.sourceAgeSeconds()).isEqualTo(1800);
        assertThat(stale.passed()).isTrue();

        var old = evaluate(200, """
                {"current":{"time":"2026-12-19T08:00:00Z","humidity":95}}
                """);
        assertThat(old.sourceFreshness()).isEqualTo("STALE");
        assertThat(old.fieldStatus()).isEqualTo("PASS");
        assertThat(old.issues()).extracting(FeedCheckResult.Issue::code).containsExactly("STALE_SOURCE");
    }

    @Test
    void unixSecondsAndIndependentFieldFailuresAreReported() throws Exception {
        var result = evaluate(200, """
                {"current":{"time":%s,"humidity":"not-a-number"}}
                """.formatted(POLLED_AT.getEpochSecond()));
        assertThat(result.sourceFreshness()).isEqualTo("FRESH");
        assertThat(result.issues()).containsExactly(new FeedCheckResult.Issue(
                "FIELD_TYPE", "/current/humidity", "Expected number, received string"));
        assertThat(evaluate(200, """
                {"current":{"humidity":101}}
                """).issues()).extracting(FeedCheckResult.Issue::code).containsExactly("TIMESTAMP_UNKNOWN", "FIELD_ABOVE_MAX");
    }

    @Test
    void httpErrorsAndInvalidJsonDoNotCountAsPassingChecks() throws Exception {
        assertThat(evaluate(503, null).issues()).extracting(FeedCheckResult.Issue::code).containsExactly("HTTP_RESPONSE");
        assertThat(evaluate(200, null).issues()).extracting(FeedCheckResult.Issue::code).containsExactly("INVALID_JSON");
        var resource = new com.autoops.entity.ResourceEntity();
        resource.setResourceUrl("https://example.com");
        resource.setFeedChecks(CHECKS);
        resource.setFeedChecksRevision(UUID.randomUUID());
        var samples = ApiMonitor.metricsForPoll(resource, new HttpProbe.ProbeResult(
                200, 5, true, null, POLLED_AT, "{} {}"));
        assertThat(samples.getFirst().getMetadata()).containsEntry("feedCheckPassed", false)
                .containsEntry("feedCheckIssue", "Expected a JSON response body");
    }

    @Test
    void rejectsUnsupportedRuleConfigurations() {
        var badPath = new FeedChecks(new FeedChecks.Freshness("$.current.time", 20), List.of());
        assertThatThrownBy(() -> FeedChecks.validate(badPath, ResourceType.API)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> FeedChecks.validate(CHECKS, ResourceType.WEBSITE)).isInstanceOf(ValidationException.class);
    }

    private FeedCheckResult evaluate(int status, String body) throws Exception {
        var poll = new HttpProbe.ProbeResult(status, 5, status == 200, null, POLLED_AT, body);
        return FeedCheckEvaluator.evaluate(CHECKS, poll, body == null ? null : json.readTree(body));
    }
}
