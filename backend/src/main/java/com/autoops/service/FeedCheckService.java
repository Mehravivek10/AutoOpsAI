package com.autoops.service;

import com.autoops.dto.FeedCheckResult;
import com.autoops.dto.FeedCheckResult.State;
import com.autoops.dto.FeedCheckResult.Transition;
import com.autoops.dto.FeedCheckResult.View;
import com.autoops.entity.DataQualityEventEntity;
import com.autoops.entity.ResourceEntity;
import com.autoops.repository.DataQualityEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

@Service
public class FeedCheckService {
    private static final String EVENT_TYPE = "FEED_CHECK";

    private final JdbcTemplate jdbc;
    private final DataQualityEventRepository events;
    private final ObjectMapper json;

    public FeedCheckService(JdbcTemplate jdbc, DataQualityEventRepository events, ObjectMapper json) {
        this.jdbc = jdbc;
        this.events = events;
        this.json = json;
    }

    @Transactional
    public void observe(UUID resourceId, UUID revision, FeedCheckResult result) {
        // Serialize observations, source edits, and deletes on the resource row.
        var current = jdbc.query("""
                SELECT id FROM resources
                WHERE id = ? AND feed_checks_revision = ? AND status = 'ACTIVE'
                FOR UPDATE
                """, (rs, row) -> rs.getObject("id", UUID.class), resourceId, revision);
        if (current.isEmpty()) return;

        var previous = latest(resourceId, revision);
        if (previous != null && !result.observedAt().isAfter(previous.latest().observedAt())) return;

        var incidentId = previous == null ? null : previous.incidentId();
        var openedAt = previous == null ? null : previous.openedAt();
        var lastGoodAt = previous == null ? null : previous.lastGoodAt();
        var lastGoodValues = previous == null ? Map.<String, Double>of() : previous.lastGoodValues();

        if (result.passed()) {
            if (incidentId != null) recordEvent(resourceId, incidentId, "RECOVERED", result);
            incidentId = null;
            openedAt = null;
            lastGoodAt = result.observedAt();
            lastGoodValues = result.numericValues();
        } else if (incidentId == null) {
            incidentId = UUID.randomUUID();
            openedAt = result.observedAt();
            recordEvent(resourceId, incidentId, "OPENED", result);
        } else if (!previous.latest().issues().equals(result.issues())
                || previous.latest().httpStatus() != result.httpStatus()) {
            recordEvent(resourceId, incidentId, "UPDATED", result);
        }

        var state = new State(result, incidentId, openedAt, lastGoodAt, lastGoodValues);
        jdbc.update("""
                INSERT INTO feed_check_states (resource_id, revision, observed_at, details)
                VALUES (?, ?, ?, CAST(? AS jsonb))
                ON CONFLICT (resource_id) DO UPDATE SET revision = EXCLUDED.revision,
                    observed_at = EXCLUDED.observed_at, details = EXCLUDED.details
                """, resourceId, revision, result.observedAt().atOffset(ZoneOffset.UTC), write(state));
    }

    @Transactional(readOnly = true)
    public View view(ResourceEntity resource) {
        var state = resource.getFeedChecksRevision() == null ? null : latest(resource.getId(), resource.getFeedChecksRevision());
        var history = events.findTop20ByResourceIdAndEventTypeOrderByObservedAtDesc(resource.getId(), EVENT_TYPE)
                .stream().map(event -> read(event.getDetails(), Transition.class)).toList();
        return new View(state, history);
    }

    private State latest(UUID resourceId, UUID revision) {
        return jdbc.query("""
                SELECT details FROM feed_check_states WHERE resource_id = ? AND revision = ?
                """, (rs, row) -> read(rs.getString("details"), State.class), resourceId, revision)
                .stream().findFirst().orElse(null);
    }

    private void recordEvent(UUID resourceId, UUID incidentId, String change, FeedCheckResult result) {
        var event = new DataQualityEventEntity();
        event.setResourceId(resourceId);
        event.setEventType(EVENT_TYPE);
        event.setSeverity(result.passed() ? "INFO" : "WARNING");
        event.setObservedAt(result.observedAt());
        event.setDetails(write(new Transition(event.getId(), incidentId, change, result.observedAt(), result.httpStatus(),
                result.latencyMs(), result.sourceAt(), result.issues())));
        events.save(event);
    }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to write feed check state", ex);
        }
    }

    private <T> T read(String value, Class<T> type) {
        try {
            return json.readValue(value, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to read feed check state", ex);
        }
    }

}
