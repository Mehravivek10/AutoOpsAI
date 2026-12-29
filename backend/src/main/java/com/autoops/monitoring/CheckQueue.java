package com.autoops.monitoring;

import com.autoops.entity.ResourceEntity;
import com.autoops.repository.ResourceRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class CheckQueue {
    record Lease(UUID token, UUID org, ResourceEntity resource, byte[] credential) {}

    private final JdbcTemplate db;
    private final ResourceRepository resources;
    private final int parallelism;
    private final int perMinute;
    private final WorkerHealth health;

    CheckQueue(WorkerHealth health, JdbcTemplate db, ResourceRepository resources, @Value("${app.engine.parallelism}") int parallelism,
               @Value("${app.engine.per-minute}") int perMinute) {
        if (parallelism < 1 || perMinute < 1) throw new IllegalArgumentException("Invalid organization limits");
        this.health = health;
        this.db = db;
        this.resources = resources;
        this.parallelism = parallelism;
        this.perMinute = perMinute;
    }

    @Transactional(timeout = 5)
    public Lease claim() {
        // Serialize only admission for one tenant. No locks or DB connections during HTTP.
        var candidate = db.query("""
                SELECT j.resource_id, j.organization_id, j.credential, j.lease_id IS NOT NULL
                FROM monitor_jobs j
                JOIN monitor_budgets b ON b.organization_id=j.organization_id
                JOIN resources r ON r.id=j.resource_id
                JOIN users u ON u.id=coalesce(r.user_id,r.sponsor_id)
                WHERE j.due_at <= now() AND (j.lease_until IS NULL OR j.lease_until <= now())
                  AND r.status='ACTIVE' AND u.enabled
                  AND (b.window_start <= now()-interval '1 minute' OR b.executions < coalesce(b.minute_limit,?))
                  AND (SELECT count(*) FROM monitor_jobs busy WHERE busy.organization_id=b.organization_id
                       AND busy.lease_until>now()) < coalesce(b.concurrency_limit,?)
                ORDER BY j.due_at,j.resource_id LIMIT 1 FOR UPDATE OF b,j SKIP LOCKED
                """, (rs, n) -> new Candidate(rs.getObject(1,UUID.class), rs.getObject(2,UUID.class),rs.getBytes(3),rs.getBoolean(4)),
                perMinute, parallelism).stream().findFirst().orElse(null);
        if (candidate == null) return null;
        // Read committed gets a fresh snapshot after the locks, including a concurrent admission.
        int reserved = db.update("""
                UPDATE monitor_budgets b SET
                  executions=CASE WHEN window_start<=now()-interval '1 minute' THEN 1 ELSE executions+1 END,
                  window_start=CASE WHEN window_start<=now()-interval '1 minute' THEN now() ELSE window_start END
                WHERE b.organization_id=? AND (window_start<=now()-interval '1 minute' OR executions<coalesce(minute_limit,?))
                  AND (SELECT count(*) FROM monitor_jobs j WHERE j.organization_id=b.organization_id
                       AND lease_until>now()) < coalesce(concurrency_limit,?)
                """, candidate.org(), perMinute, parallelism);
        if (reserved == 0) return null;
        var token = UUID.randomUUID();
        if (candidate.expired()) health.count("reclaimed");
        db.update("UPDATE monitor_jobs SET worker_id=?,claimed_at=clock_timestamp(),lease_id=?,lease_until=clock_timestamp()+interval '30 seconds' WHERE resource_id=?",
                health.id, token, candidate.id());
        return new Lease(token, candidate.org(), resources.findById(candidate.id()).orElseThrow(), candidate.credential());
    }

    private record Candidate(UUID id, UUID org, byte[] credential, boolean expired) {}
}
