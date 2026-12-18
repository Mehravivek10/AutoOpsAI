CREATE TABLE auth_rate_windows (
    bucket VARCHAR(255) PRIMARY KEY,
    attempts INTEGER NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_auth_rate_windows_expiry ON auth_rate_windows (expires_at, bucket);
CREATE INDEX idx_metrics_retention ON metrics (created_at, id);
CREATE INDEX idx_data_quality_events_retention ON data_quality_events (observed_at, id);
CREATE INDEX idx_resources_owner_status ON resources (user_id, status);
