CREATE TABLE catalog_feed_status (
    feed_id VARCHAR(64) PRIMARY KEY,
    polled_at TIMESTAMPTZ NOT NULL,
    successful_at TIMESTAMPTZ,
    http_status INTEGER NOT NULL,
    outcome VARCHAR(24) NOT NULL
);

CREATE TABLE catalog_samples (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    feed_id VARCHAR(64) NOT NULL REFERENCES catalog_feed_status(feed_id) ON DELETE CASCADE,
    metric_type VARCHAR(64) NOT NULL,
    metric_value DOUBLE PRECISION NOT NULL,
    sampled_at TIMESTAMPTZ NOT NULL,
    UNIQUE (feed_id, metric_type, sampled_at)
);

CREATE INDEX idx_catalog_samples_retention ON catalog_samples(sampled_at, id);
