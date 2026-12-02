CREATE TABLE generated_content_jobs (
    id CHAR(36) PRIMARY KEY,
    owner VARCHAR(80) NOT NULL,
    kind VARCHAR(12) NOT NULL,
    context_key VARCHAR(120) NOT NULL,
    request_hash CHAR(64) NOT NULL,
    input_json MEDIUMTEXT NULL,
    result_json MEDIUMTEXT NULL,
    status VARCHAR(12) NOT NULL DEFAULT 'QUEUED',
    lease_token CHAR(36) NULL,
    retryable BOOLEAN NOT NULL DEFAULT FALSE,
    error_message VARCHAR(300) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    queued_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    started_at TIMESTAMP(6) NULL,
    finished_at TIMESTAMP(6) NULL,
    INDEX idx_generated_jobs_pending (status, queued_at),
    INDEX idx_generated_jobs_owner (owner, kind, context_key, queued_at),
    INDEX idx_generated_jobs_finished (finished_at)
);

CREATE TABLE generation_queue_control (id INT PRIMARY KEY);
INSERT INTO generation_queue_control (id) VALUES (1);
