package com.autoops.service;

import com.autoops.entity.DataQualityEventEntity;
import com.autoops.entity.MetricEntity;
import com.autoops.entity.ResourceEntity;
import com.autoops.entity.ResourceSchemaSnapshotEntity;
import com.autoops.repository.DataQualityEventRepository;
import com.autoops.repository.MetricRepository;
import com.autoops.repository.ResourceSchemaSnapshotRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataQualityServiceTest {
    @Mock
    private ResourceSchemaSnapshotRepository snapshotRepository;
    @Mock
    private DataQualityEventRepository eventRepository;
    @Mock
    private MetricRepository metricRepository;

    @Mock
    private FeedCheckService feedChecks;

    private DataQualityService service() {
        return new DataQualityService(snapshotRepository, eventRepository, metricRepository, new ObjectMapper(), feedChecks);
    }

    @Test
    void firstSchemaObservationCreatesBaselineWithoutDriftEvent() {
        UUID resourceId = UUID.randomUUID();
        when(snapshotRepository.findById(resourceId)).thenReturn(Optional.empty());

        service().observeSchema(resourceId, Instant.parse("2026-12-01T10:00:00Z"),
                Map.of("$.temperature", "number"));

        ArgumentCaptor<ResourceSchemaSnapshotEntity> snapshot = ArgumentCaptor.forClass(ResourceSchemaSnapshotEntity.class);
        verify(snapshotRepository).save(snapshot.capture());
        assertThat(snapshot.getValue().getFields()).contains("$.temperature", "number");
        verify(eventRepository, never()).save(any());
    }

    @Test
    void changedSchemaRecordsAddedRemovedAndTypeChanges() {
        UUID resourceId = UUID.randomUUID();
        ResourceSchemaSnapshotEntity previous = new ResourceSchemaSnapshotEntity();
        previous.setResourceId(resourceId);
        previous.setSignature("old-signature");
        previous.setFields("""
                {"$.removed":"boolean","$.temperature":"string"}
                """);
        when(snapshotRepository.findById(resourceId)).thenReturn(Optional.of(previous));

        service().observeSchema(resourceId, Instant.parse("2026-12-01T10:00:00Z"),
                Map.of("$.temperature", "number", "$.humidity", "number"));

        ArgumentCaptor<DataQualityEventEntity> event = ArgumentCaptor.forClass(DataQualityEventEntity.class);
        verify(eventRepository).save(event.capture());
        assertThat(event.getValue().getEventType()).isEqualTo("SCHEMA_DRIFT");
        assertThat(event.getValue().getDetails())
                .contains("$.humidity", "$.removed", "$.temperature", "string", "number");
    }

    @Test
    void reportsFreshStaleAndUnknownSourceStates() {
        UUID resourceId = UUID.randomUUID();
        ResourceEntity resource = new ResourceEntity();
        resource.setId(resourceId);
        resource.setMonitoringFrequency(30);
        when(snapshotRepository.findById(resourceId)).thenReturn(Optional.empty());
        when(eventRepository.findTop20ByResourceIdAndEventTypeOrderByObservedAtDesc(resourceId, "SCHEMA_DRIFT"))
                .thenReturn(List.of());
        Instant now = Instant.parse("2026-12-01T10:00:00Z");

        when(metricRepository.findFirstByResourceIdAndMetricTypeAndMetricValueOrderByCreatedAtDesc(resourceId, "AVAILABILITY", 100.0))
                .thenReturn(Optional.of(metricAt(resourceId, now.minusSeconds(20))));
        assertThat(service().getResourceQuality(resource, now).freshnessStatus()).isEqualTo("FRESH");

        when(metricRepository.findFirstByResourceIdAndMetricTypeAndMetricValueOrderByCreatedAtDesc(resourceId, "AVAILABILITY", 100.0))
                .thenReturn(Optional.of(metricAt(resourceId, now.minusSeconds(60))));
        assertThat(service().getResourceQuality(resource, now).freshnessStatus()).isEqualTo("STALE");

        when(metricRepository.findFirstByResourceIdAndMetricTypeAndMetricValueOrderByCreatedAtDesc(resourceId, "AVAILABILITY", 100.0))
                .thenReturn(Optional.empty());
        assertThat(service().getResourceQuality(resource, now).freshnessStatus()).isEqualTo("UNKNOWN");
    }

    private MetricEntity metricAt(UUID resourceId, Instant createdAt) {
        MetricEntity metric = new MetricEntity();
        metric.setResourceId(resourceId);
        metric.setMetricType("AVAILABILITY");
        metric.setMetricValue(100.0);
        metric.setCreatedAt(createdAt);
        return metric;
    }
}
