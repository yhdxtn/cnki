CREATE TABLE projects (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 title VARCHAR(300) NOT NULL,
 project_type VARCHAR(40) NOT NULL,
 discipline VARCHAR(120),
 degree_level VARCHAR(60),
 target_words INT,
 citation_style VARCHAR(40) DEFAULT 'APA 7th',
 status VARCHAR(30) DEFAULT 'DRAFT',
 progress INT DEFAULT 0,
 created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 INDEX idx_projects_updated(updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE project_sections (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 project_id BIGINT NOT NULL,
 parent_id BIGINT NULL,
 title VARCHAR(255) NOT NULL,
 content LONGTEXT,
 sort_order INT DEFAULT 0,
 word_count INT DEFAULT 0,
 locked BOOLEAN DEFAULT FALSE,
 status VARCHAR(30) DEFAULT 'PENDING',
 CONSTRAINT fk_sections_project FOREIGN KEY(project_id) REFERENCES projects(id) ON DELETE CASCADE,
 CONSTRAINT fk_sections_parent FOREIGN KEY(parent_id) REFERENCES project_sections(id) ON DELETE SET NULL,
 INDEX idx_sections_project(project_id,sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE references_library (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 title VARCHAR(500) NOT NULL,
 authors VARCHAR(500),
 publication_year INT,
 source VARCHAR(500),
 doi VARCHAR(255),
 url VARCHAR(1000),
 abstract_text TEXT,
 citation_style VARCHAR(40),
 citation_text TEXT,
 status VARCHAR(30) DEFAULT 'UNVERIFIED',
 created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
 INDEX idx_reference_title(title(191)), INDEX idx_reference_year(publication_year)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE project_references (
 project_id BIGINT NOT NULL,
 reference_id BIGINT NOT NULL,
 PRIMARY KEY(project_id,reference_id),
 FOREIGN KEY(project_id) REFERENCES projects(id) ON DELETE CASCADE,
 FOREIGN KEY(reference_id) REFERENCES references_library(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE templates (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 name VARCHAR(255) NOT NULL,
 template_type VARCHAR(40) NOT NULL,
 discipline VARCHAR(120) DEFAULT '通用',
 file_path VARCHAR(1000),
 rules_json JSON,
 enabled BOOLEAN DEFAULT TRUE,
 created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE integrations (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 name VARCHAR(120) NOT NULL,
 integration_type VARCHAR(60) NOT NULL,
 base_url VARCHAR(1000),
 enabled BOOLEAN DEFAULT FALSE,
 config_json JSON,
 updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE generation_tasks (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 project_id BIGINT,
 task_type VARCHAR(40) NOT NULL,
 status VARCHAR(30) DEFAULT 'QUEUED',
 input_json JSON,
 result_path VARCHAR(1000),
 error_message TEXT,
 created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
 finished_at TIMESTAMP NULL,
 FOREIGN KEY(project_id) REFERENCES projects(id) ON DELETE SET NULL,
 INDEX idx_task_status(status,created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
