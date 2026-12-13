CREATE TABLE resource_schema_snapshots (
    resource_id UUID PRIMARY KEY REFERENCES resources(id) ON DELETE CASCADE,
    signature VARCHAR(64) NOT NULL,
    fields TEXT NOT NULL,
    observed_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE data_quality_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    resource_id UUID NOT NULL REFERENCES resources(id) ON DELETE CASCADE,
    event_type VARCHAR(50) NOT NULL,
    severity VARCHAR(20) NOT NULL,
    details TEXT NOT NULL,
    observed_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_data_quality_events_resource_time
    ON data_quality_events(resource_id, observed_at DESC);

CREATE INDEX idx_metrics_resource_type_time
    ON metrics(resource_id, metric_type, created_at DESC);
