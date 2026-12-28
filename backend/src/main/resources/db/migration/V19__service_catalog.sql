CREATE TABLE projects (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    name VARCHAR(100) NOT NULL,
    UNIQUE (organization_id, id),
    UNIQUE (organization_id, name)
);

CREATE TABLE environments (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL,
    project_id UUID NOT NULL,
    name VARCHAR(100) NOT NULL,
    FOREIGN KEY (organization_id, project_id) REFERENCES projects(organization_id, id),
    UNIQUE (organization_id, id),
    UNIQUE (project_id, name)
);

CREATE TABLE catalog_services (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL,
    environment_id UUID NOT NULL,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(1000),
    service_type VARCHAR(40) NOT NULL,
    owning_team VARCHAR(100) NOT NULL,
    criticality VARCHAR(20) NOT NULL,
    runbook VARCHAR(500),
    tags VARCHAR(250),
    FOREIGN KEY (organization_id, environment_id) REFERENCES environments(organization_id, id),
    UNIQUE (organization_id, id),
    UNIQUE (environment_id, name)
);

-- Existing personal resources keep their original IDs, account ownership and shares.
ALTER TABLE resources ALTER COLUMN user_id DROP NOT NULL;
ALTER TABLE resources ADD COLUMN IF NOT EXISTS organization_id UUID;
ALTER TABLE resources ADD COLUMN IF NOT EXISTS service_id UUID;
ALTER TABLE resources ADD COLUMN IF NOT EXISTS sponsor_id BIGINT;
ALTER TABLE resources ADD CONSTRAINT fk_resource_service
    FOREIGN KEY (organization_id, service_id) REFERENCES catalog_services(organization_id, id);
ALTER TABLE resources ADD CONSTRAINT fk_monitor_sponsor
    FOREIGN KEY (organization_id, sponsor_id) REFERENCES organization_memberships(organization_id, user_id);
ALTER TABLE resources ADD CONSTRAINT resource_ownership CHECK (
    (user_id IS NOT NULL AND organization_id IS NULL AND service_id IS NULL AND sponsor_id IS NULL)
    OR (user_id IS NULL AND organization_id IS NOT NULL AND service_id IS NOT NULL AND sponsor_id IS NOT NULL)
);
CREATE INDEX idx_service_monitors ON resources(organization_id, service_id);
CREATE INDEX idx_resource_sponsor ON resources(sponsor_id, status);
