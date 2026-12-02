ALTER TABLE projects
    ADD COLUMN language VARCHAR(2) NOT NULL DEFAULT 'ZH',
    ADD COLUMN writing_requirements TEXT NULL,
    ADD COLUMN template_requirements TEXT NULL,
    ADD COLUMN request_id CHAR(36) NULL,
    ADD UNIQUE KEY uq_projects_request (request_id);

ALTER TABLE writing_proposals
    ADD COLUMN template_requirements TEXT NULL;

ALTER TABLE project_sections
    ADD COLUMN revision INT NOT NULL DEFAULT 0;

CREATE TABLE project_materials (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    client_id CHAR(36) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    media_type VARCHAR(100) NOT NULL,
    file_size INT NOT NULL,
    extracted_text MEDIUMTEXT NOT NULL,
    file_data MEDIUMBLOB NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_project_material (project_id, client_id),
    FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE
);

CREATE TABLE proposal_materials (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    proposal_id CHAR(36) NOT NULL,
    client_id CHAR(36) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    media_type VARCHAR(100) NOT NULL,
    file_size INT NOT NULL,
    extracted_text MEDIUMTEXT NOT NULL,
    file_data MEDIUMBLOB NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_proposal_material (proposal_id, client_id),
    FOREIGN KEY (proposal_id) REFERENCES writing_proposals(id) ON DELETE CASCADE
);

CREATE TABLE project_presentations (
    project_id BIGINT NOT NULL PRIMARY KEY,
    revision INT NOT NULL,
    document MEDIUMTEXT NOT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE
);
