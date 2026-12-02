package com.autoops.monitoring;

import com.autoops.entity.MetricEntity;
import com.autoops.repository.MetricRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class MetricPersistenceService {

    private final MetricRepository metricRepository;

    public MetricPersistenceService(MetricRepository metricRepository) {
        this.metricRepository = metricRepository;
    }

    public MetricEntity persistMetric(Metric metric) {
        MetricEntity e = new MetricEntity();
        e.setResourceId(metric.getResourceId());
        e.setDashboardId(metric.getDashboardId());
        e.setMetricType(metric.getMetricType());
        e.setMetricValue(metric.getValue());
        e.setCreatedAt(metric.getTimestamp());
        if (metric.getMetadata() != null) {
            try {
                com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper();
                e.setMetadata(om.writeValueAsString(metric.getMetadata()));
            } catch (Exception ex) {
                e.setMetadata("{}");
            }
        }
        metricRepository.save(e);
        return e;
    }
}