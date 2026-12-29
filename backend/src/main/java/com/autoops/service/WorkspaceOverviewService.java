package com.autoops.service;

import com.autoops.exception.ValidationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class WorkspaceOverviewService {
    private static final Map<String, Duration> RANGES = Map.of("15m", Duration.ofMinutes(15),
            "1h", Duration.ofHours(1), "24h", Duration.ofDays(1), "7d", Duration.ofDays(7), "30d", Duration.ofDays(30));
    private static final long BUCKET_COUNT = 48;

    private final JdbcTemplate jdbc;

    public WorkspaceOverviewService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Overview get(long ownerId, String range) {
        var window = RANGES.get(range);
        if (window == null) throw new ValidationException("Choose a time range from 15 minutes to 30 days");

        var end = Instant.now().atOffset(ZoneOffset.UTC);
        var start = end.minus(window);
        var day = end.minusDays(1);
        long seconds = window.toSeconds();
        long bucket = (seconds + BUCKET_COUNT - 1) / BUCKET_COUNT;

        var telemetry = jdbc.query("""
                SELECT FLOOR(EXTRACT(EPOCH FROM m.created_at) / ?) AS bucket,
                       AVG(m.metric_value) FILTER (WHERE m.metric_type <> 'AVAILABILITY') AS mean,
                       COUNT(*) FILTER (WHERE m.metric_type = 'AVAILABILITY') AS checks,
                       100 - AVG(m.metric_value) FILTER (WHERE m.metric_type = 'AVAILABILITY') AS error_rate,
                       percentile_cont(0.50) WITHIN GROUP (ORDER BY m.metric_value)
                          FILTER (WHERE m.metric_type <> 'AVAILABILITY') AS p50,
                       percentile_cont(0.95) WITHIN GROUP (ORDER BY m.metric_value)
                          FILTER (WHERE m.metric_type <> 'AVAILABILITY') AS p95,
                       percentile_cont(0.99) WITHIN GROUP (ORDER BY m.metric_value)
                          FILTER (WHERE m.metric_type <> 'AVAILABILITY') AS p99,
                       COUNT(m.metric_value) FILTER (WHERE m.metric_type <> 'AVAILABILITY') AS latency_samples
                FROM resources r JOIN metrics m ON m.resource_id = r.id
                WHERE r.user_id = ? AND m.created_at >= ? AND m.created_at < ?
                  AND m.metric_type IN ('AVAILABILITY', 'RESPONSE_TIME', 'LATENCY')
                GROUP BY bucket ORDER BY bucket
                """, (rs, row) -> new Bucket(Instant.ofEpochSecond(rs.getLong("bucket") * bucket),
                rs.getObject("p50", Double.class), rs.getObject("p95", Double.class), rs.getObject("p99", Double.class),
                rs.getObject("mean", Double.class), rs.getLong("latency_samples"), rs.getLong("checks"),
                rs.getObject("error_rate", Double.class)),
                bucket, ownerId, start, end);

        var uptime = jdbc.query("""
                SELECT date_trunc('day', m.created_at, 'UTC') AS day,
                       AVG(m.metric_value) AS uptime, COUNT(*) AS checks
                FROM resources r JOIN metrics m ON m.resource_id = r.id
                WHERE r.user_id = ? AND m.metric_type = 'AVAILABILITY'
                   AND m.created_at >= ? AND m.created_at < ?
                GROUP BY day ORDER BY day
                """, (rs, row) -> new Day(asInstant(rs.getObject("day", OffsetDateTime.class)),
                rs.getObject("uptime", Double.class), rs.getLong("checks")),
                ownerId, end.truncatedTo(ChronoUnit.DAYS).minusDays(29), end);

        var endpoints = jdbc.query("""
                SELECT r.id, r.resource_name, r.resource_url, r.resource_type, r.status,
                       latest.created_at AS checked_at, latest.metric_value AS availability,
                       latency.metric_value AS latency, daily.uptime,
                       CASE WHEN j.due_at < now()-interval '30 seconds' THEN 'UNKNOWN' ELSE j.health END AS health,
                       coalesce(fs.details ->> 'openedAt', to_jsonb(i.started_at) #>> '{}') AS opened_at,
                       fs.details #>> '{latest,issues,0,message}' AS issue
                FROM resources r
                LEFT JOIN LATERAL (
                    SELECT created_at, metric_value FROM metrics
                    WHERE resource_id = r.id AND metric_type = 'AVAILABILITY' AND created_at < ?
                    ORDER BY created_at DESC LIMIT 1
                ) latest ON true
                LEFT JOIN LATERAL (
                    SELECT metric_value FROM metrics
                    WHERE resource_id = r.id AND metric_type = CASE r.resource_type
                        WHEN 'WEBSITE' THEN 'LATENCY' ELSE 'RESPONSE_TIME' END
                    AND created_at = latest.created_at
                    LIMIT 1
                ) latency ON true
                LEFT JOIN LATERAL (
                    SELECT AVG(metric_value) AS uptime FROM metrics
                    WHERE resource_id = r.id AND metric_type = 'AVAILABILITY' AND created_at >= ? AND created_at < ?
                ) daily ON true
                LEFT JOIN monitor_jobs j ON j.resource_id=r.id
                LEFT JOIN monitor_incidents i ON i.resource_id=r.id AND i.resolved_at IS NULL
                LEFT JOIN feed_check_states fs ON fs.resource_id = r.id AND fs.revision = r.feed_checks_revision
                 AND fs.details ->> 'incidentId' IS NOT NULL
                WHERE r.user_id = ?
                ORDER BY r.resource_name, r.id
                """, (rs, row) -> {
            var checked = asInstant(rs.getObject("checked_at", OffsetDateTime.class));
            var openedAt = rs.getString("opened_at");
            String status = switch (rs.getString("health")) {
                case "PAUSED" -> "paused";
                case "UNAVAILABLE" -> "down";
                case "DEGRADED" -> "degraded";
                case "HEALTHY" -> openedAt == null ? "up" : "degraded";
                case null, default -> "unknown";
            };
            return new Endpoint(rs.getObject("id", UUID.class), rs.getString("resource_name"), rs.getString("resource_url"),
                    "WEBSITE".equals(rs.getString("resource_type")) ? "HEAD" : "GET", status, checked,
                    rs.getObject("latency", Double.class), rs.getObject("uptime", Double.class),
                    openedAt, rs.getString("issue"));
        }, end, day, end, ownerId);

        long checks = telemetry.stream().filter(item -> item.errorRate() != null).mapToLong(Bucket::checks).sum();
        long latencySamples = telemetry.stream().mapToLong(Bucket::latencySamples).sum();
        double weightedErrors = telemetry.stream().filter(item -> item.errorRate() != null)
                .mapToDouble(item -> item.errorRate() * item.checks()).sum();
        double weightedLatency = telemetry.stream().filter(item -> item.mean() != null)
                .mapToDouble(item -> item.mean() * item.latencySamples()).sum();
        var summary = new Summary(checks == 0 ? null : 100 - weightedErrors / checks,
                latencySamples == 0 ? null : weightedLatency / latencySamples,
                endpoints.stream().filter(endpoint -> endpoint.openedAt() != null).count(),
                checks / (seconds / 60.0), checks);
        return new Overview(end.toInstant(), bucket, summary, telemetry, uptime, endpoints);
    }

    private static Instant asInstant(OffsetDateTime date) {
        return date == null ? null : date.toInstant();
    }

    public record Overview(Instant to, long bucketSeconds, Summary summary, List<Bucket> telemetry,
                           List<Day> uptime, List<Endpoint> endpoints) {}
    public record Summary(Double uptime, Double averageLatency, long incidents, double checksPerMinute, long checks) {}
    public record Bucket(Instant at, Double p50, Double p95, Double p99, Double mean, long latencySamples,
                         long checks, Double errorRate) {}
    public record Day(Instant at, Double uptime, long checks) {}
    public record Endpoint(UUID id, String name, String url, String method, String status, Instant checked,
                           Double latency, Double uptime, String openedAt, String issue) {}
}
