CREATE TABLE residue_findings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_id BIGINT NULL,
    target_system VARCHAR(50) NOT NULL,
    external_account_id VARCHAR(255) NOT NULL,
    entitlement_key VARCHAR(150) NULL,
    severity VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    detected_at DATETIME(6) NOT NULL,
    resolved_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_residue_employee FOREIGN KEY (employee_id) REFERENCES employees (id)
);
