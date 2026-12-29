package com.autoops.monitoring;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Legacy personal dashboard controls. Resource writes schedule their own jobs via V20. */
@Service
public class MonitoringService {
    private final JdbcTemplate db;
    private final boolean postgres;

    public MonitoringService(JdbcTemplate db, @Value("${spring.datasource.url}") String url) {
        this.db = db;
        this.postgres = url.startsWith("jdbc:postgresql:");
    }

    public void startForResource(UUID id) {
        if (postgres) db.update("""
                UPDATE monitor_jobs j SET due_at=now(),health='UNKNOWN',changed_at=clock_timestamp()
                FROM resources r WHERE r.id=j.resource_id AND r.id=? AND r.status='ACTIVE' AND j.due_at IS NULL
                """,id);
    }

    public void stopForResource(UUID id) {
        if (postgres) db.update("""
                UPDATE monitor_jobs SET due_at=NULL,health='PAUSED',lease_id=NULL,lease_until=NULL,
                    failures=0,successes=0,retries=0,first_failure=NULL,changed_at=clock_timestamp()
                WHERE resource_id=?
                """,id);
    }
}
