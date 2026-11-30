package com.autoops.monitoring;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public class Metric {
    private UUID resourceId;
    private String metricType;
    private Double value;
    private Instant timestamp;
    private Map<String, Object> metadata;
    private UUID dashboardId;
    private static final String HEALTH = "/health";

    //http://localhost:<port>/health
    public Metric(UUID resourceId, String metricType, Double value, Instant timestamp, Map<String, Object> metadata) {
        this.resourceId = resourceId;
        this.metricType = metricType;
        this.value = value;
        this.timestamp = timestamp;
        this.metadata = metadata;
    }

    public UUID getResourceId() { return resourceId; }
    public String getMetricType() { return metricType; }
    public Double getValue() { return value; }
    public Instant getTimestamp() { return timestamp; }
    public Map<String, Object> getMetadata() { return metadata; }
    public UUID getDashboardId() { return dashboardId; }
    public void setDashboardId(UUID dashboardId) { this.dashboardId = dashboardId; }
}
