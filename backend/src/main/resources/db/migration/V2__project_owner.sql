ALTER TABLE projects ADD COLUMN owner_id BIGINT NULL, ADD INDEX idx_projects_owner(owner_id);
