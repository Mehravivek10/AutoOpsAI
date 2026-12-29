package com.autoops.monitoring;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Component
public class RetentionJob {
    private static final Logger log = LoggerFactory.getLogger(RetentionJob.class);

    private final JdbcTemplate jdbc;
    private final Duration metricRetention;
    private final int batchSize;
    private final int maxBatches;

    public RetentionJob(JdbcTemplate jdbc, @Value("${app.retention.metrics}") Duration metricRetention,
                        @Value("${app.retention.batch-size}") int batchSize,
                        @Value("${app.retention.max-batches}") int maxBatches) {
        if (metricRetention.isNegative() || batchSize < 1 || maxBatches < 1) {
            throw new IllegalArgumentException("Retention needs a non-negative duration and positive batch limits");
        }
        this.jdbc = jdbc;
        this.metricRetention = metricRetention;
        this.batchSize = batchSize;
        this.maxBatches = maxBatches;
    }

    @Scheduled(initialDelayString = "${app.retention.interval}", fixedDelayString = "${app.retention.interval}")
    public void prune() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        prune("auth_rate_windows", "bucket", "expires_at", now.minusHours(1));
        if (!metricRetention.isZero()) {
            OffsetDateTime cutoff = now.minus(metricRetention);
            if (jdbc.getDataSource() != null && "PostgreSQL".equals(jdbc.execute(
                    (org.springframework.jdbc.core.ConnectionCallback<String>) c -> c.getMetaData().getDatabaseProductName()))) {
                prune("monitor_runs", "id", "observed_at", cutoff);
            }
            int metrics = prune("metrics", "id", "created_at", cutoff);
            int events = prune("data_quality_events", "id", "observed_at", cutoff);
            int catalog = prune("catalog_samples", "id", "sampled_at", cutoff);
            if (metrics + events + catalog > 0) {
                log.info("Retention removed {} metrics, {} data quality events, and {} catalog samples older than {}",
                        metrics, events, catalog, cutoff);
            }
        }
    }

    private int prune(String table, String key, String timestamp, OffsetDateTime cutoff) {
        // Identifiers are constants at the call sites. Each batch commits and releases its locks.
        String sql = """
                DELETE FROM %1$s WHERE %2$s IN (
                    SELECT %2$s FROM %1$s WHERE %3$s < ?
                    ORDER BY %3$s, %2$s LIMIT ? FOR UPDATE SKIP LOCKED
                )
                """.formatted(table, key, timestamp);
        int total = 0;
        for (int batch = 0; batch < maxBatches; batch++) {
            int deleted = jdbc.update(sql, cutoff, batchSize);
            total += deleted;
            if (deleted < batchSize) {
                break;
            }
        }
        return total;
    }
}
