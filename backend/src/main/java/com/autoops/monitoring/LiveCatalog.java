package com.autoops.monitoring;

import com.autoops.exception.ResourceNotFoundException;
import com.autoops.service.TimeSeriesService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

@Component
public class LiveCatalog {
    private static final Logger log = LoggerFactory.getLogger(LiveCatalog.class);

    private static final List<Feed> FEEDS = List.of(
            new Feed("delhi-weather", "Delhi weather", "Open-Meteo", false,
                    "https://api.open-meteo.com/v1/forecast?latitude=28.6139&longitude=77.2090&current=temperature_2m,relative_humidity_2m,wind_speed_10m&timeformat=unixtime&timezone=GMT",
                    List.of(new Metric("temperature", "Temperature", "°C", "/current/temperature_2m"),
                            new Metric("humidity", "Relative humidity", "%", "/current/relative_humidity_2m"),
                            new Metric("wind", "Wind speed", "km/h", "/current/wind_speed_10m"))),
            new Feed("delhi-weather-hourly", "Delhi weather history", "Open-Meteo", true,
                    "https://api.open-meteo.com/v1/forecast?latitude=28.6139&longitude=77.2090&hourly=temperature_2m,relative_humidity_2m&timeformat=unixtime&timezone=GMT&past_hours=24&forecast_hours=1",
                    List.of(new Metric("temperature", "Temperature", "°C", "/hourly/temperature_2m"),
                            new Metric("humidity", "Relative humidity", "%", "/hourly/relative_humidity_2m"))),
            new Feed("global-earthquakes", "Global earthquakes", "USGS", false,
                    "https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson",
                    List.of(new Metric("count", "Magnitude 4.5+ earthquakes in the past day", "events", "/metadata/count"))),
            new Feed("github-docs", "GitHub Docs repository", "GitHub", false,
                    "https://api.github.com/repos/github/docs",
                    List.of(new Metric("stars", "Stars", "stars", "/stargazers_count"),
                            new Metric("forks", "Forks", "forks", "/forks_count"),
                            new Metric("issues", "Open issues and pull requests", "items", "/open_issues_count")))
    );

    private final HttpProbe probe;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final TransactionTemplate transaction;
    private final TimeSeriesService series;
    private final boolean enabled;

    public LiveCatalog(HttpProbe probe, JdbcTemplate jdbc, ObjectMapper json, TransactionTemplate transaction,
                       TimeSeriesService series, @Value("${app.catalog.enabled}") boolean enabled) {
        this.probe = probe;
        this.jdbc = jdbc;
        this.json = json;
        this.transaction = transaction;
        this.series = series;
        this.enabled = enabled;
    }

    public List<FeedView> feeds() {
        var statuses = jdbc.query("""
                SELECT feed_id, polled_at, successful_at, http_status, outcome FROM catalog_feed_status
                """, (rs, row) -> new FeedStatus(rs.getString("feed_id"),
                rs.getObject("polled_at", OffsetDateTime.class),
                rs.getObject("successful_at", OffsetDateTime.class), rs.getInt("http_status"), rs.getString("outcome")));
        return FEEDS.stream().map(feed -> new FeedView(feed.id(), feed.name(), feed.provider(), feed.url(), feed.hourly(), enabled,
                feed.metrics().stream().map(metric -> new MetricView(metric.id(), metric.label(), metric.unit())).toList(),
                statuses.stream().filter(status -> status.id().equals(feed.id())).findFirst().orElse(null))).toList();
    }

    public TimeSeriesService.Series range(String feedId, String metric, Instant from, Instant to) {
        boolean supported = FEEDS.stream().anyMatch(feed -> feed.id().equals(feedId)
                && feed.metrics().stream().anyMatch(item -> item.id().equals(metric)));
        if (!supported) throw new ResourceNotFoundException("Catalog feed or metric not found");
        return series.catalog(feedId, metric, from, to);
    }

    @Scheduled(initialDelayString = "PT2S", fixedDelayString = "${app.catalog.interval}")
    public void collect() {
        if (!enabled) return;
        for (var feed : FEEDS) {
            try {
                collect(feed);
            } catch (RuntimeException ex) {
                log.warn("Unable to store live catalog feed {}", feed.id(), ex);
            }
        }
    }

    private void collect(Feed feed) {
        var response = probe.probe(feed.url(), true);
        var values = new ArrayList<Sample>();
        if (response.success() && response.statusCode() < 300) {
            try {
                var body = json.readTree(response.responseBody());
                if (body != null) collectValues(feed, body, response.timestamp(), values);
            } catch (IOException ignored) {
                // A malformed provider response records a failed poll without creating sample values.
            }
        }
        var polled = response.timestamp().atOffset(ZoneOffset.UTC);
        var metricsPresent = new HashSet<String>();
        values.forEach(value -> metricsPresent.add(value.metric()));
        boolean pass = metricsPresent.size() == feed.metrics().size();
        String outcome = pass ? "AVAILABLE" : values.isEmpty() ? "UNAVAILABLE" : "PARTIAL";

        transaction.executeWithoutResult(status -> {
            jdbc.update("""
                    INSERT INTO catalog_feed_status (feed_id, polled_at, successful_at, http_status, outcome)
                    VALUES (?, ?, ?, ?, ?)
                    ON CONFLICT (feed_id) DO UPDATE SET polled_at = EXCLUDED.polled_at,
                       successful_at = COALESCE(EXCLUDED.successful_at, catalog_feed_status.successful_at),
                       http_status = EXCLUDED.http_status, outcome = EXCLUDED.outcome
                    WHERE catalog_feed_status.polled_at < EXCLUDED.polled_at
                    """, feed.id(), polled, pass ? polled : null, response.statusCode(), outcome);
            if (!values.isEmpty()) {
                jdbc.batchUpdate("""
                        INSERT INTO catalog_samples (feed_id, metric_type, metric_value, sampled_at)
                        VALUES (?, ?, ?, ?) ON CONFLICT (feed_id, metric_type, sampled_at) DO NOTHING
                        """, values.stream().map(value -> new Object[]{feed.id(), value.metric(), value.value(),
                        value.timestamp().atOffset(ZoneOffset.UTC)}).toList());
            }
        });
    }

    private static void collectValues(Feed feed, JsonNode body, Instant polledAt, List<Sample> samples) {
        if (!feed.hourly()) {
            for (var metric : feed.metrics()) addValue(samples, metric, body.at(metric.path()), polledAt);
            return;
        }
        // Take only the provider's recent hourly model values, excluding future values.
        var times = body.at("/hourly/time");
        long now = polledAt.getEpochSecond();
        for (var metric : feed.metrics()) {
            var readings = body.at(metric.path());
            if (!times.isArray() || !readings.isArray()) continue;
            for (int index = 0; index < Math.min(30, Math.min(times.size(), readings.size())); index++) {
                var time = times.get(index);
                long seconds = time.asLong();
                if (time.isIntegralNumber() && seconds >= now - 25 * 3600 && seconds <= now) {
                    addValue(samples, metric, readings.get(index), Instant.ofEpochSecond(seconds));
                }
            }
        }
    }

    private static void addValue(List<Sample> samples, Metric metric, JsonNode node, Instant at) {
        if (node.isNumber() && Double.isFinite(node.doubleValue())) {
            samples.add(new Sample(metric.id(), node.doubleValue(), at));
        }
    }

    private record Sample(String metric, double value, Instant timestamp) {}
    private record Feed(String id, String name, String provider, boolean hourly, String url, List<Metric> metrics) {}
    private record Metric(String id, String label, String unit, String path) {}

    public record MetricView(String id, String label, String unit) {}
    public record FeedView(String id, String name, String provider, String sourceUrl, boolean providerTimestamps, boolean collecting,
                           List<MetricView> metrics, FeedStatus status) {}
    public record FeedStatus(String id, OffsetDateTime polledAt, OffsetDateTime successfulAt, int httpStatus, String outcome) {}
}
