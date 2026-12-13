package com.autoops.monitoring;

import com.autoops.entity.MetricEntity;
import com.autoops.repository.MetricRepository;
import com.autoops.service.DataQualityService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.TreeMap;
import java.util.UUID;

@Service
public class MetricPersistenceService {

    private final MetricRepository metricRepository;
    private final DataQualityService dataQualityService;
    private final ObjectMapper objectMapper;

    public MetricPersistenceService(
            MetricRepository metricRepository,
            DataQualityService dataQualityService,
            ObjectMapper objectMapper) {
        this.metricRepository = metricRepository;
        this.dataQualityService = dataQualityService;
        this.objectMapper = objectMapper;
    }

    public MetricEntity persistMetric(Metric metric) {
        if ("SCHEMA_SNAPSHOT".equals(metric.getMetricType())) {
            TreeMap<String, String> schema = objectMapper.convertValue(
                    metric.getMetadata().get("schema"),
                    new TypeReference<>() {});
            dataQualityService.observeSchema(metric.getResourceId(), metric.getTimestamp(), schema);
            return null;
        }

        MetricEntity e = new MetricEntity();
        e.setResourceId(metric.getResourceId());
        e.setDashboardId(metric.getDashboardId());
        e.setMetricType(metric.getMetricType());
        e.setMetricValue(metric.getValue());
        e.setCreatedAt(metric.getTimestamp());
        if (metric.getMetadata() != null) {
            try {
                e.setMetadata(objectMapper.writeValueAsString(metric.getMetadata()));
            } catch (Exception ex) {
                throw new IllegalStateException("Unable to serialize metric metadata", ex);
            }
        }
        metricRepository.save(e);
        return e;
    }
}