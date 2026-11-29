CREATE TABLE approval_requests (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_id BIGINT NOT NULL,
    requested_by_user_id BIGINT NULL,
    approver_user_id BIGINT NULL,
    lifecycle_action VARCHAR(40) NOT NULL,
    status VARCHAR(32) NOT NULL,
    token_hash VARCHAR(64) NULL,
    token_expires_at DATETIME(6) NULL,
    decision_reason TEXT NULL,
    decided_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uq_approvals_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_approvals_employee FOREIGN KEY (employee_id) REFERENCES employees (id),
    CONSTRAINT fk_approvals_requested_by FOREIGN KEY (requested_by_user_id) REFERENCES users (id),
    CONSTRAINT fk_approvals_approver FOREIGN KEY (approver_user_id) REFERENCES users (id)
);
