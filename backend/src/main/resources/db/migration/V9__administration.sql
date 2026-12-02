CREATE TABLE admin_settings (
    id INT PRIMARY KEY,
    page_size INT NOT NULL DEFAULT 25,
    version INT NOT NULL DEFAULT 0,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK (id = 1),
    CHECK (page_size IN (10, 25, 50))
);

INSERT INTO admin_settings (id, page_size) VALUES (1, 25);

CREATE TABLE admin_setting_changes (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    actor VARCHAR(80) NOT NULL,
    old_page_size INT NOT NULL,
    new_page_size INT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE model_call_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    model VARCHAR(120) NOT NULL,
    operation VARCHAR(32) NOT NULL,
    status VARCHAR(20) NOT NULL,
    error_code VARCHAR(32) NULL,
    duration_ms BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_model_call_created (created_at)
);
