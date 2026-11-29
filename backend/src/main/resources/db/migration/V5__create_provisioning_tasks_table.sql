CREATE TABLE provisioning_tasks (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_id BIGINT NOT NULL,
    approval_request_id BIGINT NULL,
    target_system VARCHAR(50) NOT NULL,
    operation VARCHAR(50) NOT NULL,
    entitlement_key VARCHAR(150) NOT NULL,
    status VARCHAR(32) NOT NULL,
    attempt_count INT NOT NULL DEFAULT 0,
    max_attempts INT NOT NULL DEFAULT 3,
    error_code VARCHAR(64) NULL,
    error_message VARCHAR(500) NULL,
    executed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_prov_tasks_employee FOREIGN KEY (employee_id) REFERENCES employees (id),
    CONSTRAINT fk_prov_tasks_approval FOREIGN KEY (approval_request_id) REFERENCES approval_requests (id)
);
