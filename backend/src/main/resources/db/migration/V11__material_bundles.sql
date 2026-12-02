CREATE TABLE project_material_bundles (
    project_id BIGINT NOT NULL PRIMARY KEY,
    revision INT NOT NULL,
    title VARCHAR(160) NOT NULL,
    draft TEXT NOT NULL,
    sources_json MEDIUMTEXT NOT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE
);

CREATE TABLE proposal_material_bundles (
    proposal_id CHAR(36) NOT NULL PRIMARY KEY,
    revision INT NOT NULL,
    title VARCHAR(160) NOT NULL,
    draft TEXT NOT NULL,
    sources_json MEDIUMTEXT NOT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (proposal_id) REFERENCES writing_proposals(id) ON DELETE CASCADE
);
