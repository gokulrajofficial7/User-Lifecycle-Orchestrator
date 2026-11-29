CREATE TABLE access_grants (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_id BIGINT NOT NULL,
    policy_id BIGINT NULL,
    target_system VARCHAR(50) NOT NULL,
    entitlement_key VARCHAR(150) NOT NULL,
    external_account_id VARCHAR(255) NULL,
    status VARCHAR(32) NOT NULL,
    granted_at DATETIME(6) NOT NULL,
    revoked_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_grants_employee FOREIGN KEY (employee_id) REFERENCES employees (id),
    CONSTRAINT fk_grants_policy FOREIGN KEY (policy_id) REFERENCES policies (id)
);
