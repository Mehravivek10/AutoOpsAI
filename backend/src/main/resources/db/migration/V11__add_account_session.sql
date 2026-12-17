ALTER TABLE users ADD COLUMN session_id UUID;

UPDATE users SET roles = 'ROLE_USER' WHERE roles IS NULL OR TRIM(roles) = '';
