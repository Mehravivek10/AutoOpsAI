package com.autoops.service;

import com.autoops.dto.ResourceQualityDTO;
import com.autoops.entity.DataQualityEventEntity;
import com.autoops.entity.MetricEntity;
import com.autoops.entity.ResourceEntity;
import com.autoops.entity.ResourceSchemaSnapshotEntity;
import com.autoops.repository.DataQualityEventRepository;
import com.autoops.repository.MetricRepository;
import com.autoops.repository.ResourceSchemaSnapshotRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

@Service
public class DataQualityService {
    private static final String SCHEMA_DRIFT_EVENT = "SCHEMA_DRIFT";
    private static final TypeReference<TreeMap<String, String>> SCHEMA_TYPE = new TypeReference<>() {};
    private static final TypeReference<Map<String, Object>> DETAILS_TYPE = new TypeReference<>() {};

    private final ResourceSchemaSnapshotRepository snapshotRepository;
    private final DataQualityEventRepository eventRepository;
    private final MetricRepository metricRepository;
    private final ObjectMapper objectMapper;
    private final FeedCheckService feedChecks;

    public DataQualityService(
            ResourceSchemaSnapshotRepository snapshotRepository,
            DataQualityEventRepository eventRepository,
            MetricRepository metricRepository,
            ObjectMapper objectMapper, FeedCheckService feedChecks) {
        this.snapshotRepository = snapshotRepository;
        this.eventRepository = eventRepository;
        this.metricRepository = metricRepository;
        this.objectMapper = objectMapper;
        this.feedChecks = feedChecks;
    }

    @Transactional
    public void observeSchema(UUID resourceId, Instant observedAt, Map<String, String> observedSchema) {
        TreeMap<String, String> canonicalSchema = new TreeMap<>(observedSchema);
        String serializedSchema = writeJson(canonicalSchema);
        String signature = signatureOf(serializedSchema);
        ResourceSchemaSnapshotEntity snapshot = snapshotRepository.findById(resourceId).orElse(null);

        if (snapshot != null && !snapshot.getSignature().equals(signature)) {
            Map<String, Object> changes = diff(readSchema(snapshot.getFields()), canonicalSchema);
            DataQualityEventEntity event = new DataQualityEventEntity();
            event.setResourceId(resourceId);
            event.setEventType(SCHEMA_DRIFT_EVENT);
            event.setSeverity("WARNING");
            event.setDetails(writeJson(changes));
            event.setObservedAt(observedAt);
            eventRepository.save(event);
        }

        if (snapshot == null) {
            snapshot = new ResourceSchemaSnapshotEntity();
            snapshot.setResourceId(resourceId);
        }
        snapshot.setSignature(signature);
        snapshot.setFields(serializedSchema);
        snapshot.setObservedAt(observedAt);
        snapshotRepository.save(snapshot);
    }

    @Transactional(readOnly = true)
    public ResourceQualityDTO getResourceQuality(ResourceEntity resource, Instant now) {
        UUID resourceId = resource.getId();
        MetricEntity latestSuccess = metricRepository
                .findFirstByResourceIdAndMetricTypeAndMetricValueOrderByCreatedAtDesc(resourceId, "AVAILABILITY", 100.0)
                .orElse(null);
        int monitoringFrequency = resource.getMonitoringFrequency() == null ? 60 : resource.getMonitoringFrequency();
        long staleAfterSeconds = Math.max(60L, (long) monitoringFrequency * 2);
        Instant lastSuccessAt = latestSuccess == null ? null : latestSuccess.getCreatedAt();
        long ageSeconds = lastSuccessAt == null
                ? 0
                : Math.max(0, Duration.between(lastSuccessAt, now).getSeconds());
        String freshnessStatus = lastSuccessAt == null ? "UNKNOWN"
                : ageSeconds < staleAfterSeconds ? "FRESH" : "STALE";

        ResourceSchemaSnapshotEntity snapshot = snapshotRepository.findById(resourceId).orElse(null);
        List<ResourceQualityDTO.SchemaDriftEvent> recentChanges = eventRepository
                .findTop20ByResourceIdAndEventTypeOrderByObservedAtDesc(resourceId, SCHEMA_DRIFT_EVENT)
                .stream()
                .map(event -> new ResourceQualityDTO.SchemaDriftEvent(
                        event.getId(),
                        event.getSeverity(),
                        event.getObservedAt(),
                        readDetails(event.getDetails())))
                .toList();

        return new ResourceQualityDTO(
                resourceId,
                freshnessStatus,
                lastSuccessAt,
                ageSeconds,
                staleAfterSeconds,
                snapshot == null ? null : snapshot.getSignature(),
                snapshot == null ? null : snapshot.getObservedAt(),
                snapshot == null ? Map.of() : readSchema(snapshot.getFields()),
                recentChanges,
                feedChecks.view(resource));
    }

    private Map<String, Object> diff(Map<String, String> before, Map<String, String> after) {
        Map<String, String> added = new LinkedHashMap<>();
        Map<String, String> removed = new LinkedHashMap<>();
        Map<String, Map<String, String>> changedTypes = new LinkedHashMap<>();

        after.forEach((path, type) -> {
            String previousType = before.get(path);
            if (previousType == null) added.put(path, type);
            else if (!previousType.equals(type)) {
                changedTypes.put(path, Map.of("from", previousType, "to", type));
            }
        });
        before.forEach((path, type) -> {
            if (!after.containsKey(path)) removed.put(path, type);
        });

        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("added", added);
        changes.put("removed", removed);
        changes.put("changedTypes", changedTypes);
        return changes;
    }

    private TreeMap<String, String> readSchema(String json) {
        try {
            return objectMapper.readValue(json, SCHEMA_TYPE);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to read persisted resource schema", ex);
        }
    }

    private Map<String, Object> readDetails(String json) {
        try {
            return objectMapper.readValue(json, DETAILS_TYPE);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to read persisted data-quality event", ex);
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to serialize data-quality state", ex);
        }
    }

    private String signatureOf(String canonicalSchema) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonicalSchema.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}
