package com.autoops.monitoring;

import com.autoops.constants.ResourceType;
import com.autoops.repository.DashboardRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class CheckResults {
    private final JdbcTemplate db;
    private final WorkerHealth healthMetrics;
    private final MetricPersistenceService metrics;
    private final MonitoringEventPublisher publisher;
    private final DashboardRepository dashboards;
    private final MonitoringLimits limits;
    private final int failureThreshold, recoveryThreshold, maxRetries;

    CheckResults(WorkerHealth healthMetrics, JdbcTemplate db, MetricPersistenceService metrics, MonitoringEventPublisher publisher,
                 DashboardRepository dashboards, MonitoringLimits limits, @Value("${app.engine.failures}") int failures,
                 @Value("${app.engine.recovery}") int recovery, @Value("${app.engine.retries}") int retries) {
        if (failures < 1 || recovery < 1 || retries < 0 || retries > 6) throw new IllegalArgumentException("Invalid thresholds");
        this.healthMetrics=healthMetrics;
        this.db = db;
        this.metrics = metrics;
        this.publisher = publisher;
        this.dashboards = dashboards;
        this.limits = limits;
        this.failureThreshold = failures;
        this.recoveryThreshold = recovery;
        this.maxRetries = retries;
    }

    private record State(int failures, int successes, int retries, OffsetDateTime firstFailure, OffsetDateTime now) {}

    @Transactional(timeout = 10)
    public boolean accept(CheckQueue.Lease lease, HttpProbe.ProbeResult result) {
        var resource = lease.resource();
        var id = resource.getId();
        // Same lock order as edits and deletes. Check the fence after obtaining the resource lock.
        if (db.queryForList("SELECT id FROM resources WHERE id=? AND status='ACTIVE' FOR UPDATE", id).isEmpty()) return false;
        var state = db.query("""
                SELECT failures,successes,retries,first_failure,clock_timestamp() FROM monitor_jobs
                WHERE resource_id=? AND organization_id=? AND lease_id=? AND worker_id=? AND lease_until>clock_timestamp() FOR UPDATE
                """, (rs,n) -> new State(rs.getInt(1),rs.getInt(2),rs.getInt(3),
                rs.getObject(4,OffsetDateTime.class),rs.getObject(5,OffsetDateTime.class)),id,lease.org(),lease.token(),healthMetrics.id)
                .stream().findFirst().orElse(null);
        if (state == null) return false;
        boolean infra = result.statusCode() == 0 || result.error() != null;
        boolean pass = result.success();
        int status = result.statusCode();
        int inserted = db.update("""
                INSERT INTO monitor_runs(id,organization_id,resource_id,outcome,http_status,latency_ms,worker_id,claimed_at,scheduled_at)
                SELECT lease_id,organization_id,resource_id,?,?,?,worker_id,claimed_at,due_at
                FROM monitor_jobs WHERE resource_id=? AND lease_id=? ON CONFLICT(id) DO NOTHING
                """, infra ? "INFRA" : pass ? "PASS" : "FAIL",
                infra ? null : status, infra ? null : result.latencyMs(),id,lease.token());
        if (inserted == 0) return false;

        double interval = limits.interval(resource.getMonitoringFrequency());
        int retries = 0;
        int failures = state.failures(), successes = state.successes();
        var first = state.firstFailure();
        String health = "UNKNOWN";
        if (infra) {
            if (state.retries() < maxRetries) {
                double cap = Math.min(interval, 2 << state.retries());
                interval = java.util.concurrent.ThreadLocalRandom.current().nextDouble(cap / 2, cap);
                retries = state.retries() + 1;
            }
        } else {
            persist(lease, result);
            UUID incident = db.query("""
                    SELECT id FROM monitor_incidents WHERE resource_id=? AND resolved_at IS NULL FOR UPDATE
                    """, (rs,n) -> rs.getObject(1,UUID.class),id).stream().findFirst().orElse(null);
            if (pass) {
                failures = 0;
                first = null;
                successes = Math.min(recoveryThreshold, successes + 1);
                health = "HEALTHY";
                if (incident != null) {
                    if (successes >= recoveryThreshold) {
                        db.update("UPDATE monitor_incidents SET resolved_at=clock_timestamp(),updated_at=clock_timestamp() WHERE id=?", incident);
                        event(incident,"RECOVERED",status);
                    } else {
                        health = "DEGRADED";
                        event(incident,"RECOVERING",status);
                    }
                }
            } else {
                successes = 0;
                if (failures++ == 0) first = state.now();
                health = "DEGRADED";
                if (incident != null) {
                    db.update("UPDATE monitor_incidents SET observations=observations+1,updated_at=clock_timestamp() WHERE id=?",incident);
                    event(incident,"FAILED",status);
                    health = "UNAVAILABLE";
                } else if (failures >= failureThreshold) {
                    try {
                        incident = db.queryForObject("""
                            INSERT INTO monitor_incidents(organization_id,resource_id,service_id,severity,started_at,observations)
                            SELECT ?,r.id,r.service_id,CASE WHEN s.criticality='CRITICAL' THEN 'CRITICAL' ELSE 'HIGH' END,?,?
                            FROM resources r LEFT JOIN catalog_services s ON s.id=r.service_id WHERE r.id=? RETURNING id
                            """,UUID.class,lease.org(),first,failures,id);
                        event(incident,"OPENED",status);
                        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                            @Override public void afterCommit() { healthMetrics.count("opened"); }
                        });
                    } catch (RuntimeException failure) {
                        healthMetrics.count("incident.errors");
                        throw failure;
                    }
                    health = "UNAVAILABLE";
                }
            }
        }
        int completed = db.update("""
                UPDATE monitor_jobs SET lease_id=NULL,lease_until=NULL,changed_at=clock_timestamp(),
                    due_at=clock_timestamp()+? * interval '1 second',health=?,retries=?,failures=?,successes=?,
                    first_failure=?,last_check=CASE WHEN ? THEN last_check ELSE clock_timestamp() END
                WHERE resource_id=? AND lease_id=? AND lease_until>clock_timestamp()
                """,interval,health,retries,failures,successes,first,infra,id,lease.token());
        if (completed != 1) throw new IllegalStateException("Expired result fence");
        return true;
    }

    private void event(UUID id, String type, int status) {
        db.update("INSERT INTO incident_events(incident_id,event,http_status) VALUES (?,?,?)",id,type,status);
    }

    private void persist(CheckQueue.Lease lease, HttpProbe.ProbeResult result) {
        var resource = lease.resource();
        var samples = resource.getResourceType() == ResourceType.API
                ? ApiMonitor.metricsForPoll(resource,result) : WebsiteMonitor.metricsForPoll(resource,result);
        var dashboard = dashboards.findByResourceId(resource.getId()).stream().findFirst().orElse(null);
        for (var sample : samples) {
            if (dashboard != null) sample.setDashboardId(dashboard.getId());
            metrics.persistMetric(sample);
        }
        if (resource.getUserId() != null) {
            var username = db.queryForObject("SELECT username FROM users WHERE id=?",String.class,resource.getUserId());
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() {
                    for (var sample : samples) {
                        if (sample.getValue() != null) publisher.publishMetricUpdate(username,resource.getId(),
                                null,sample.getMetricType(),sample.getValue());
                    }
                }
            });
        }
    }
}
