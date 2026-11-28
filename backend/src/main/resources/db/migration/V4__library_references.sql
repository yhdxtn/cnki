CREATE TABLE library_references (
 id VARCHAR(36) PRIMARY KEY,
 owner VARCHAR(80) NOT NULL,
 title VARCHAR(600) NOT NULL,
 authors VARCHAR(800),
 year INT,
 source VARCHAR(500),
 doi VARCHAR(200),
 url VARCHAR(1000),
 notes TEXT,
 citation_style VARCHAR(40) NOT NULL DEFAULT 'APA 7th',
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 INDEX idx_library_owner (owner, updated_at)
);
