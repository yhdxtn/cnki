CREATE TABLE proposal_writing_jobs (
 id CHAR(36) PRIMARY KEY,
 proposal_id CHAR(36) NOT NULL,
 operation VARCHAR(20) NOT NULL,
 request_hash CHAR(64) NOT NULL,
 expected_version INT NOT NULL,
 result_version INT NULL,
 instructions TEXT NOT NULL,
 model_prompt MEDIUMTEXT NULL,
 selection_start INT NULL,
 selection_end INT NULL,
 points INT NOT NULL,
 characters INT NOT NULL,
 status VARCHAR(12) NOT NULL DEFAULT 'QUEUED',
 lease_token CHAR(36) NULL,
 retryable BOOLEAN NOT NULL DEFAULT FALSE,
 error_message VARCHAR(300) NULL,
 created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 started_at TIMESTAMP(6) NULL,
 finished_at TIMESTAMP(6) NULL,
 FOREIGN KEY (proposal_id) REFERENCES writing_proposals(id) ON DELETE CASCADE,
 INDEX idx_writing_jobs_pending (status, created_at),
 INDEX idx_writing_jobs_proposal (proposal_id, created_at)
);

ALTER TABLE writing_ledger ADD COLUMN actor VARCHAR(80) NULL;
ALTER TABLE writing_versions ADD COLUMN request_hash CHAR(64) NULL;
