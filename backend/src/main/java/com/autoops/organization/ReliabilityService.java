package com.autoops.organization;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@Service
public class ReliabilityService {
    private final NamedParameterJdbcTemplate sql;
    private final OrganizationService organizations;

    ReliabilityService(NamedParameterJdbcTemplate sql, OrganizationService organizations) {
        this.sql = sql;
        this.organizations = organizations;
    }

    private static final String SCOPE = """
            WITH scoped AS (
              SELECT j.resource_id, r.resource_name AS monitor, r.service_id, s.name AS service,
                     CASE WHEN j.due_at IS NULL THEN 'PAUSED'
                          WHEN j.due_at < now()-interval '30 seconds' THEN 'UNKNOWN'
                          ELSE j.health END AS health, j.last_check
              FROM monitor_jobs j JOIN resources r ON j.resource_id=r.id
              LEFT JOIN catalog_services s ON s.organization_id=j.organization_id AND s.id=r.service_id
              LEFT JOIN environments e ON e.organization_id=j.organization_id AND e.id=s.environment_id
              WHERE j.organization_id=:org AND (cast(:project AS uuid) IS NULL OR e.project_id=:project)
                AND (cast(:env AS uuid) IS NULL OR e.id=:env)
            )
            """;
    private static final String RUNS = SCOPE + """
            , samples AS (
              SELECT c.*, r.observed_at, r.outcome, r.http_status, r.latency_ms
              FROM monitor_runs r JOIN scoped c ON c.resource_id=r.resource_id
              WHERE r.organization_id=:org AND r.observed_at>=now()-:minutes * interval '1 minute'
            )
            """;

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ, timeout=8)
    public Map<String,Object> snapshot(UUID org, long actor, UUID project, UUID env, int minutes) {
        organizations.requireAccess(org,actor);
        if (minutes<1 || minutes>43200) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Range must be 1–43200 minutes");
        var p = new MapSqlParameterSource().addValue("org",org).addValue("project",project)
                .addValue("env",env).addValue("minutes",minutes).addValue("bucket",Math.max(1,minutes));
        var services = sql.queryForList(SCOPE + """
                SELECT s.name,s.id, CASE
                    WHEN bool_or(c.health='UNAVAILABLE') THEN 'UNAVAILABLE'
                    WHEN bool_or(c.health='DEGRADED') THEN 'DEGRADED'
                    WHEN bool_or(c.health='UNKNOWN') OR count(c.resource_id)=0 THEN 'UNKNOWN'
                    WHEN bool_or(c.health='HEALTHY') THEN 'HEALTHY' ELSE 'PAUSED' END AS health
                FROM catalog_services s JOIN environments e ON s.environment_id=e.id
                LEFT JOIN scoped c ON c.service_id=s.id
                WHERE s.organization_id=:org AND (cast(:project AS uuid) IS NULL OR e.project_id=:project)
                  AND (cast(:env AS uuid) IS NULL OR e.id=:env) GROUP BY s.id ORDER BY s.name
                """,p);
        var monitors = sql.queryForList(SCOPE+"SELECT * FROM scoped ORDER BY monitor",p);
        var stats = sql.queryForMap(RUNS + """
                SELECT count(*) AS checks, avg(latency_ms) AS average,
                  percentile_cont(0.95) WITHIN GROUP (ORDER BY latency_ms) AS p95,
                  avg(CASE WHEN outcome='PASS' THEN 100.0 ELSE 0 END) AS availability
                FROM samples WHERE outcome<>'INFRA'
                """,p);
        var history = sql.queryForList(RUNS + """
                SELECT floor(extract(epoch FROM observed_at)/:bucket)*:bucket*1000 AS time,
                    avg(CASE WHEN outcome='PASS' THEN 100.0 ELSE 0 END) AS availability, count(*) AS checks
                FROM samples WHERE outcome<>'INFRA' GROUP BY 1 ORDER BY 1
                """,p);
        var failures = sql.queryForList(RUNS + """
                SELECT monitor,service,observed_at,http_status,outcome FROM samples
                WHERE outcome<>'PASS' ORDER BY observed_at DESC LIMIT 10
                """,p);
        var incidents = sql.queryForList(SCOPE + """
                SELECT i.id,c.monitor,c.service,i.severity,i.started_at,i.acknowledged_at,i.resolved_at,i.observations
                FROM monitor_incidents i JOIN scoped c ON c.resource_id=i.resource_id
                WHERE i.organization_id=:org AND (i.resolved_at IS NULL OR i.resolved_at>=now()-:minutes*interval '1 minute')
                ORDER BY i.resolved_at IS NULL DESC,i.updated_at DESC LIMIT 100
                """,p);
        var active = sql.queryForObject(SCOPE + """
                SELECT count(*) FROM monitor_incidents i JOIN scoped c ON i.resource_id=c.resource_id
                WHERE i.organization_id=:org AND i.resolved_at IS NULL
                """,p,Long.class);
        return Map.of("services",services,"monitors",monitors,"stats",stats,"history",history,
                "failures",failures,"incidents",incidents,"activeIncidents",active);
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public List<Map<String,Object>> timeline(UUID org, long actor, UUID incident) {
        organizations.requireAccess(org,actor);
        var events = sql.queryForList("""
                SELECT e.event,e.occurred_at,e.http_status,e.actor_id FROM incident_events e
                JOIN monitor_incidents i ON i.id=e.incident_id WHERE i.organization_id=:org AND i.id=:id
                ORDER BY e.id DESC LIMIT 100
                """,Map.of("org",org,"id",incident));
        if (events.isEmpty()) throw missing();
        return events;
    }

    @Transactional
    public void change(UUID org, long actor, UUID incident, boolean resolve) {
        var access = organizations.lockWorkspace(org,actor);
        if (access.role()==OrganizationService.Role.VIEWER) throw new AccessDeniedException("Forbidden");
        var db = sql.getJdbcTemplate();
        // Same order as the worker, job first, incident second.
        var id = db.query("""
                SELECT j.resource_id FROM monitor_jobs j JOIN monitor_incidents i ON j.resource_id=i.resource_id
                WHERE j.organization_id=? AND i.id=? FOR UPDATE OF j
                """,(r,n)->r.getObject(1,UUID.class),org,incident).stream().findFirst().orElseThrow(this::missing);
        int changed = db.update(resolve ? """
                UPDATE monitor_incidents SET resolved_at=clock_timestamp(),updated_at=clock_timestamp()
                WHERE id=? AND organization_id=? AND resolved_at IS NULL
                """ : """
                UPDATE monitor_incidents SET acknowledged_at=clock_timestamp(),updated_at=clock_timestamp()
                WHERE id=? AND organization_id=? AND resolved_at IS NULL AND acknowledged_at IS NULL
                """,incident,org);
        if (changed==0) throw new ResponseStatusException(HttpStatus.CONFLICT,"Incident already updated");
        if (resolve) db.update("""
                UPDATE monitor_jobs SET failures=0,successes=0,first_failure=NULL,changed_at=clock_timestamp()
                WHERE resource_id=?
                """,id);
        db.update("INSERT INTO incident_events(incident_id,event,actor_id) VALUES (?,?,?)",
                incident,resolve ? "RESOLVED" : "ACKNOWLEDGED",actor);
    }

    private ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND,"Incident not found");
    }
}
