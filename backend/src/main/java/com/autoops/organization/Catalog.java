package com.autoops.organization;

import com.autoops.constants.ResourceType;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Component
class Catalog {
    enum Kind { REST_API, WEB_APPLICATION, MICROSERVICE, GRAPHQL_API, DATABASE, MESSAGE_BROKER,
        BACKGROUND_WORKER, SCHEDULED_JOB, THIRD_PARTY_API, EXTERNAL_DEPENDENCY }
    enum Criticality { LOW, MEDIUM, HIGH, CRITICAL }

    record ServiceInput(@NotBlank @Size(max=100) String name, @NotNull Kind type,
                        @NotBlank @Size(max=100) String team, @NotNull Criticality criticality,
                        @Size(max=1000) String description, @Size(max=250) String tags,
                        @Size(max=500) @Pattern(regexp="^$|https://[A-Za-z0-9.-]+(?:/[^\\s]*)?") String runbook) {}
    record MonitorInput(@NotBlank @Size(max=100) String name, @NotNull ResourceType type,
                        @NotBlank @Size(max=2048) String url, @Min(10) @Max(86400) int interval,
                        @Size(max=2048) @Pattern(regexp="[A-Za-z0-9._~+/=-]*") String bearerToken) {
        @Override public String toString() { return "MonitorInput[redacted]"; }
    }
    record State(@NotNull Boolean active) {}
    record Project(UUID id, String name) {}
    record Environment(UUID id, UUID projectId, String name) {}
    record Entry(UUID id, UUID environmentId, String name, String type, String team, String criticality,
                 String description, String tags, String runbook) {}
    record Monitor(UUID id, UUID serviceId, String name, String type, String url, int interval,
                   String status, OffsetDateTime checked, Double availability) {}
    record Snapshot(List<Project> projects, List<Environment> environments, List<Entry> services,
                    List<Monitor> monitors) {}

    private final JdbcTemplate jdbc;

    Catalog(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    // Called inside the same repeatable-read transaction as the membership check.
    Snapshot read(UUID org, boolean showTargets) {
        var projects = jdbc.query("SELECT id, name FROM projects WHERE organization_id = ? ORDER BY name",
                (r, i) -> new Project(r.getObject(1, UUID.class), r.getString(2)), org);
        var environments = jdbc.query("SELECT id, project_id, name FROM environments WHERE organization_id = ? ORDER BY name",
                (r, i) -> new Environment(r.getObject(1, UUID.class), r.getObject(2, UUID.class), r.getString(3)), org);
        var services = jdbc.query("""
                SELECT id, environment_id, name, service_type, owning_team, criticality, description, tags, runbook
                FROM catalog_services WHERE organization_id = ? ORDER BY name
                """, (r, i) -> new Entry(r.getObject(1, UUID.class), r.getObject(2, UUID.class), r.getString(3),
                r.getString(4), r.getString(5), r.getString(6), r.getString(7), r.getString(8), r.getString(9)), org);
        var monitors = jdbc.query("""
                SELECT r.id, r.service_id, r.resource_name, r.resource_type, r.resource_url, r.monitoring_frequency,
                       r.status, latest.created_at, latest.metric_value
                FROM resources r LEFT JOIN metrics latest ON latest.id = (
                    SELECT id FROM metrics WHERE resource_id = r.id AND metric_type = 'AVAILABILITY'
                    ORDER BY created_at DESC, id DESC LIMIT 1
                ) WHERE r.organization_id = ? ORDER BY r.resource_name, r.id
                """, (r, i) -> new Monitor(r.getObject(1, UUID.class), r.getObject(2, UUID.class), r.getString(3),
                r.getString(4), showTargets ? r.getString(5) : null, r.getInt(6), r.getString(7),
                r.getObject(8, OffsetDateTime.class), r.getObject(9, Double.class)), org);
        return new Snapshot(projects, environments, services, monitors);
    }
}
