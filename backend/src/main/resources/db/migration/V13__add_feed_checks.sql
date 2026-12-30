ALTER TABLE resources
    ADD COLUMN feed_checks JSONB,
    ADD COLUMN feed_checks_revision UUID;

CREATE TABLE feed_check_states (
    resource_id UUID PRIMARY KEY REFERENCES resources(id) ON DELETE CASCADE,
    revision UUID NOT NULL,
    observed_at TIMESTAMPTZ NOT NULL,
    details JSONB NOT NULL
);
