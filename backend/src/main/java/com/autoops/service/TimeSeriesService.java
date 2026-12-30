package com.autoops.service;

import com.autoops.exception.ValidationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Service
public class TimeSeriesService {
    private static final long MAX_RANGE_SECONDS = Duration.ofDays(30).toSeconds();
    private static final int TARGET_BUCKETS = 120;

    private final JdbcTemplate jdbc;

    public TimeSeriesService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Series resource(UUID id, String metricType, Instant start, Instant end) {
        if (!metricType.matches("[A-Z0-9_]{1,100}")) throw new ValidationException("Invalid metric type");
        return query("metrics", "created_at", "resource_id", id, metricType, start, end);
    }

    public Series catalog(String feed, String metricType, Instant start, Instant end) {
        return query("catalog_samples", "sampled_at", "feed_id", feed, metricType, start, end);
    }

    private Series query(String table, String timestamp, String key, Object id, String metric, Instant start, Instant end) {
        if (!end.isAfter(start) || Duration.between(start, end).compareTo(Duration.ofSeconds(MAX_RANGE_SECONDS)) > 0
                || end.isAfter(Instant.now().plusSeconds(300)) || start.isBefore(Instant.EPOCH)) {
            throw new ValidationException("Select a valid time range of up to 30 days");
        }
        long range = Duration.between(start, end).toSeconds();
        long bucket = Math.max(1, (range + TARGET_BUCKETS - 1) / TARGET_BUCKETS);
        // Identifiers come from the two fixed callers. The bucket groups matching indexed rows only.
        var points = jdbc.query("""
                SELECT FLOOR(EXTRACT(EPOCH FROM %2$s) / ?) AS bucket,
                       AVG(metric_value) AS average, MIN(metric_value) AS minimum,
                       MAX(metric_value) AS maximum, COUNT(*) AS samples
                FROM %1$s
                WHERE %3$s = ? AND metric_type = ? AND %2$s >= ? AND %2$s < ? AND metric_value IS NOT NULL
                GROUP BY bucket ORDER BY bucket
                """.formatted(table, timestamp, key),
                (rs, row) -> new Point(Instant.ofEpochSecond(rs.getLong("bucket") * bucket), rs.getDouble("average"),
                        rs.getDouble("minimum"), rs.getDouble("maximum"), rs.getLong("samples")),
                bucket, id, metric, start.atOffset(ZoneOffset.UTC), end.atOffset(ZoneOffset.UTC));
        return new Series(start, end, bucket, points);
    }

    public record Series(Instant from, Instant to, long bucketSeconds, List<Point> points) {}
    public record Point(Instant at, double average, double minimum, double maximum, long count) {}
}
