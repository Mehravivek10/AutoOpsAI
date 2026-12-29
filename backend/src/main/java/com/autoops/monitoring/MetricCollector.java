package com.autoops.monitoring;

import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/**
 * MetricCollector subscribes to an Observable<Metric>, persists metrics and publishes events.
 */
public class MetricCollector {
    private static final Logger log = LoggerFactory.getLogger(MetricCollector.class);

    private final MetricPersistenceService persistenceService;
    private final MonitoringEventPublisher eventPublisher;
    private final UUID resourceId;
    private final UUID dashboardId;
    private final String username;

    private Disposable disposable;

    public MetricCollector(UUID resourceId, String username, MetricPersistenceService persistenceService, MonitoringEventPublisher eventPublisher) {
        this(resourceId, null, username, persistenceService, eventPublisher);
    }

    public MetricCollector(UUID resourceId, UUID dashboardId, String username, MetricPersistenceService persistenceService, MonitoringEventPublisher eventPublisher) {
        this.resourceId = resourceId;
        this.dashboardId = dashboardId;
        this.username = username;
        this.persistenceService = persistenceService;
        this.eventPublisher = eventPublisher;
    }

    public void subscribe(Observable<Metric> source) {
        this.disposable = source
                .observeOn(Schedulers.io())
                .subscribe(metric -> {
                    try {
                        metric.setDashboardId(dashboardId);
                        persistenceService.persistMetric(metric);
                        if ("SCHEMA_SNAPSHOT".equals(metric.getMetricType())
                                || "FEED_CHECK_RESULT".equals(metric.getMetricType())) return;
                        // Organization telemetry is only available through membership-checked REST reads.
                        if (username == null) return;
                        eventPublisher.publishMetricUpdate(username, metric.getResourceId(), null, metric.getMetricType(), metric.getValue());
                    } catch (Exception ex) {
                        log.warn("Failed to persist/publish metric: {}", ex.getClass().getSimpleName());
                    }
                }, err -> log.error("Metric stream error for resourceId={}: {}", resourceId, err.getClass().getSimpleName()));
    }

    public void stop() {
        if (disposable != null && !disposable.isDisposed()) disposable.dispose();
    }
}