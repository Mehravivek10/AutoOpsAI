CREATE TABLE monitor_budgets (
    organization_id uuid PRIMARY KEY REFERENCES organizations(id) ON DELETE CASCADE,
    window_start timestamptz NOT NULL DEFAULT now(),
    executions integer NOT NULL DEFAULT 0,
    concurrency_limit integer CHECK (concurrency_limit BETWEEN 1 AND 128),
    minute_limit integer CHECK (minute_limit BETWEEN 1 AND 10000)
);
INSERT INTO monitor_budgets(organization_id) SELECT id FROM organizations;

CREATE FUNCTION add_monitor_budget() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO monitor_budgets(organization_id) VALUES (NEW.id);
    RETURN NEW;
END $$;
CREATE TRIGGER organization_budget AFTER INSERT ON organizations
    FOR EACH ROW EXECUTE FUNCTION add_monitor_budget();

CREATE TABLE monitor_jobs (
    resource_id uuid PRIMARY KEY REFERENCES resources(id) ON DELETE CASCADE,
    organization_id uuid NOT NULL REFERENCES monitor_budgets(organization_id),
    due_at timestamptz,
    lease_id uuid,
    lease_until timestamptz,
    retries integer NOT NULL DEFAULT 0,
    failures integer NOT NULL DEFAULT 0,
    successes integer NOT NULL DEFAULT 0,
    first_failure timestamptz,
    last_check timestamptz,
    changed_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    health text NOT NULL CHECK (health IN ('UNKNOWN','HEALTHY','DEGRADED','UNAVAILABLE','PAUSED')),
    credential bytea,
    CHECK ((lease_id IS NULL) = (lease_until IS NULL)),
    UNIQUE(organization_id, resource_id)
);
CREATE INDEX jobs_ready ON monitor_jobs(due_at) WHERE due_at IS NOT NULL;
CREATE INDEX jobs_busy ON monitor_jobs(organization_id, lease_until);

INSERT INTO monitor_jobs(resource_id, organization_id, due_at, health)
SELECT r.id, coalesce(r.organization_id,o.id),
       CASE WHEN r.status='ACTIVE' THEN now() END,
       CASE WHEN r.status='ACTIVE' THEN 'UNKNOWN' ELSE 'PAUSED' END
FROM resources r LEFT JOIN organizations o ON o.personal_owner_id=r.user_id;

-- Enqueue and invalidate old leases in the same commit as configuration changes.
CREATE FUNCTION sync_monitor_job() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP='UPDATE' AND
       (NEW.status,NEW.resource_url,NEW.resource_type,NEW.monitoring_frequency,NEW.feed_checks_revision)
       IS NOT DISTINCT FROM
       (OLD.status,OLD.resource_url,OLD.resource_type,OLD.monitoring_frequency,OLD.feed_checks_revision)
    THEN RETURN NEW; END IF;
    INSERT INTO monitor_jobs(resource_id,organization_id,due_at,health)
    VALUES (NEW.id,coalesce(NEW.organization_id,(SELECT id FROM organizations WHERE personal_owner_id=NEW.user_id)),
            CASE WHEN NEW.status='ACTIVE' THEN now() END,
            CASE WHEN NEW.status='ACTIVE' THEN 'UNKNOWN' ELSE 'PAUSED' END)
    ON CONFLICT(resource_id) DO UPDATE SET
        due_at=excluded.due_at, health=excluded.health, lease_id=NULL, lease_until=NULL,
        retries=0, successes=0, failures=0, first_failure=NULL, last_check=NULL, changed_at=clock_timestamp(),
        credential=CASE WHEN OLD.resource_url=NEW.resource_url THEN monitor_jobs.credential END;
    RETURN NEW;
END $$;
CREATE TRIGGER resource_schedule AFTER INSERT OR UPDATE ON resources
    FOR EACH ROW EXECUTE FUNCTION sync_monitor_job();

CREATE TABLE monitor_runs (
    id uuid PRIMARY KEY,
    organization_id uuid NOT NULL,
    resource_id uuid NOT NULL,
    observed_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    outcome text NOT NULL CHECK(outcome IN ('PASS','FAIL','INFRA')),
    http_status integer,
    latency_ms bigint,
    FOREIGN KEY(organization_id,resource_id) REFERENCES monitor_jobs(organization_id,resource_id) ON DELETE CASCADE
);
CREATE INDEX runs_tenant_time ON monitor_runs(organization_id,observed_at DESC);
CREATE INDEX runs_retention ON monitor_runs(observed_at);
CREATE INDEX runs_resource_time ON monitor_runs(resource_id,observed_at DESC);

CREATE TABLE monitor_incidents (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id uuid NOT NULL,
    resource_id uuid NOT NULL,
    service_id uuid,
    severity text NOT NULL,
    started_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    acknowledged_at timestamptz,
    resolved_at timestamptz,
    observations integer NOT NULL,
    FOREIGN KEY(organization_id,resource_id) REFERENCES monitor_jobs(organization_id,resource_id) ON DELETE CASCADE,
    FOREIGN KEY(organization_id,service_id) REFERENCES catalog_services(organization_id,id)
);
CREATE UNIQUE INDEX one_active_incident ON monitor_incidents(resource_id) WHERE resolved_at IS NULL;
CREATE INDEX incidents_tenant ON monitor_incidents(organization_id,updated_at DESC);
CREATE TABLE incident_events (
    id bigserial PRIMARY KEY,
    incident_id uuid NOT NULL REFERENCES monitor_incidents(id) ON DELETE CASCADE,
    occurred_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    event text NOT NULL,
    http_status integer,
    actor_id bigint REFERENCES users(id) ON DELETE SET NULL
);
CREATE INDEX timeline ON incident_events(incident_id,id);
