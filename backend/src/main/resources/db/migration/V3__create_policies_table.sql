CREATE TABLE policies (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    description TEXT NULL,
    department VARCHAR(100) NULL,
    job_title VARCHAR(100) NULL,
    employment_type VARCHAR(50) NULL,
    target_system VARCHAR(50) NOT NULL,
    entitlement_key VARCHAR(150) NOT NULL,
    requires_approval BOOLEAN NOT NULL DEFAULT TRUE,
    auto_revoke_on_exit BOOLEAN NOT NULL DEFAULT TRUE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    priority INT NOT NULL DEFAULT 100,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uq_policies_name UNIQUE (name)
);
