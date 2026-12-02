CREATE TABLE project_library_links (
    project_id BIGINT NOT NULL,
    reference_id VARCHAR(36) NOT NULL,
    PRIMARY KEY (project_id, reference_id),
    FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE,
    FOREIGN KEY (reference_id) REFERENCES library_references(id) ON DELETE CASCADE
);

CREATE TABLE proposal_library_links (
    proposal_id CHAR(36) NOT NULL,
    reference_id VARCHAR(36) NOT NULL,
    PRIMARY KEY (proposal_id, reference_id),
    FOREIGN KEY (proposal_id) REFERENCES writing_proposals(id) ON DELETE CASCADE,
    FOREIGN KEY (reference_id) REFERENCES library_references(id) ON DELETE CASCADE
);
