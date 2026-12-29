package com.autoops.monitoring;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@Component
class WorkerHealth {
    final UUID id = UUID.randomUUID();
    private final JdbcTemplate db;
    private final MeterRegistry registry;
    private final boolean enabled;
    private final int lanes;
    private volatile boolean stopped;
    private final AtomicInteger busy = new AtomicInteger();
    private final AtomicInteger alive = new AtomicInteger();
    private final AtomicInteger lost = new AtomicInteger();
    private final AtomicInteger pending = new AtomicInteger();
    private final AtomicInteger expired = new AtomicInteger();
    private final AtomicInteger lag = new AtomicInteger();
    private final AtomicInteger reachable = new AtomicInteger();
    private final Timer claim;

    WorkerHealth(JdbcTemplate db, MeterRegistry registry, @Value("${app.engine.workers}") int lanes,
                 @Value("${spring.datasource.url}") String url) {
        this.db=db;
        this.lanes=lanes;
        this.registry=registry;
        enabled=url.startsWith("jdbc:postgresql:");
        registry.gauge("autoops.worker.busy",busy);
        registry.gauge("autoops.workers.live",alive);
        registry.gauge("autoops.workers.stale",lost);
        registry.gauge("autoops.jobs.pending",pending);
        registry.gauge("autoops.jobs.expired",expired);
        registry.gauge("autoops.jobs.lag.seconds",lag);
        registry.gauge("autoops.database.reachable",reachable);
        claim=registry.timer("autoops.claim");
        for (String name : new String[]{"pass","fail","infra","errors","rejected","reclaimed","incident.errors","opened"})
            registry.counter("autoops.check."+name);
    }

    void count(String name) { registry.counter("autoops.check."+name).increment(); }
    void claimTime(long nanos) { claim.record(nanos,TimeUnit.NANOSECONDS); }
    void executing(int delta) { busy.addAndGet(delta); }

    @Scheduled(fixedDelay=5000)
    synchronized void heartbeat() {
        if (!enabled || stopped) return;
        try {
            if (lanes>0) db.update("""
                    INSERT INTO monitor_workers(id,lanes) VALUES (?,?)
                    ON CONFLICT(id) DO UPDATE SET heartbeat_at=clock_timestamp(),stopped_at=NULL
                    """,id,lanes);
            db.query("""
                    SELECT count(*) FILTER(WHERE heartbeat_at>=now()-interval '15 seconds'),
                           count(*) FILTER(WHERE heartbeat_at<now()-interval '15 seconds')
                    FROM monitor_workers WHERE stopped_at IS NULL AND heartbeat_at>now()-interval '24 hours'
                    """, rs -> { alive.set(rs.getInt(1)); lost.set(rs.getInt(2)); });
            db.query("""
                    SELECT count(*) FILTER(WHERE lease_until IS NULL OR lease_until<=now()),
                           count(*) FILTER(WHERE lease_until<=now()),
                           greatest(0,extract(epoch FROM now()-min(due_at)))
                    FROM monitor_jobs WHERE due_at<=now()
                    """, rs -> { pending.set(rs.getInt(1)); expired.set(rs.getInt(2)); lag.set(rs.getInt(3)); });
            reachable.set(1);
        } catch (RuntimeException e) {
            reachable.set(0);
            count("errors");
        }
    }

    synchronized void stop() {
        stopped=true;
        if (enabled && lanes>0) {
            try { db.update("UPDATE monitor_workers SET stopped_at=clock_timestamp() WHERE id=?",id); }
            catch (RuntimeException ignored) { reachable.set(0); }
        }
    }
}
