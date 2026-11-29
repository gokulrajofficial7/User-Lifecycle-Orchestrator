CREATE TABLE integration_configs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    system_name VARCHAR(50) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    base_url VARCHAR(500) NULL,
    config_json TEXT NULL,
    last_health_check_at DATETIME(6) NULL,
    health_status VARCHAR(32) NOT NULL DEFAULT 'UNKNOWN',
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uq_integration_system_name UNIQUE (system_name)
);
