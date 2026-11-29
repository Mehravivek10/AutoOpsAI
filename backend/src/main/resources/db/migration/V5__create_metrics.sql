-- Flyway migration: create metrics table
CREATE TABLE IF NOT EXISTS metrics (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    resource_id uuid NOT NULL,
    dashboard_id uuid,
    metric_type varchar(100) NOT NULL,
    metric_value double precision,
    metadata jsonb,
    created_at timestamptz DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_metrics_resource_id ON metrics(resource_id);
CREATE INDEX IF NOT EXISTS idx_metrics_dashboard_id ON metrics(dashboard_id);
CREATE INDEX IF NOT EXISTS idx_metrics_metric_type ON metrics(metric_type);

