CREATE TABLE monitor_workers (
    id uuid PRIMARY KEY,
    lanes int NOT NULL CHECK (lanes BETWEEN 1 AND 32),
    heartbeat_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    stopped_at timestamptz
);
CREATE INDEX workers_live ON monitor_workers(heartbeat_at) WHERE stopped_at IS NULL;
ALTER TABLE monitor_jobs ADD COLUMN worker_id uuid, ADD COLUMN claimed_at timestamptz;
ALTER TABLE monitor_runs ADD COLUMN worker_id uuid, ADD COLUMN claimed_at timestamptz, ADD COLUMN scheduled_at timestamptz;
CREATE INDEX jobs_expired ON monitor_jobs(lease_until) WHERE lease_until IS NOT NULL;
CREATE INDEX jobs_ready_unleased ON monitor_jobs(due_at,resource_id) WHERE due_at IS NOT NULL AND lease_id IS NULL;
