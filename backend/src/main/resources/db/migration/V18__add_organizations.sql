CREATE TABLE organizations (
    id UUID PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    personal_owner_id BIGINT UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE organization_memberships (
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role VARCHAR(16) NOT NULL CHECK (role IN ('OWNER', 'ADMIN', 'ENGINEER', 'VIEWER')),
    PRIMARY KEY (organization_id, user_id)
);
CREATE INDEX idx_organization_memberships_user ON organization_memberships(user_id, organization_id);

CREATE TABLE organization_monitors (
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    resource_id UUID NOT NULL REFERENCES resources(id) ON DELETE CASCADE,
    PRIMARY KEY (organization_id, resource_id)
);
CREATE INDEX idx_organization_monitors_resource ON organization_monitors(resource_id);

INSERT INTO organizations (id, name, personal_owner_id)
SELECT gen_random_uuid(), 'Personal workspace', id FROM users;

INSERT INTO organization_memberships (organization_id, user_id, role)
SELECT id, personal_owner_id, 'OWNER' FROM organizations WHERE personal_owner_id IS NOT NULL;
