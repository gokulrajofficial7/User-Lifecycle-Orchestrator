ALTER TABLE employees ADD COLUMN revocation_due_at DATETIME(6) NULL;
ALTER TABLE employees ADD COLUMN revocation_completed_at DATETIME(6) NULL;

ALTER TABLE residue_findings
    ADD COLUMN verification_status VARCHAR(32) NULL;

CREATE TABLE hr_events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id VARCHAR(128) NOT NULL,
    source VARCHAR(64) NOT NULL,
    event_type VARCHAR(32) NOT NULL,
    employee_code VARCHAR(64) NULL,
    employee_id BIGINT NULL,
    employment_status VARCHAR(64) NULL,
    exit_date DATE NULL,
    occurred_at DATETIME(6) NOT NULL,
    status VARCHAR(32) NOT NULL,
    payload_json LONGTEXT NOT NULL,
    failure_reason VARCHAR(500) NULL,
    emergency BOOLEAN NOT NULL DEFAULT FALSE,
    processed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_hr_events_event_id UNIQUE (event_id)
);

CREATE INDEX idx_hr_events_status_created ON hr_events (status, created_at);
CREATE INDEX idx_hr_events_employee_id ON hr_events (employee_id);

CREATE TABLE reconciliation_runs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    run_type VARCHAR(32) NOT NULL,
    expired_leases_recovered INT NOT NULL DEFAULT 0,
    pending_grants_checked INT NOT NULL DEFAULT 0,
    employees_finalized INT NOT NULL DEFAULT 0,
    residue_findings_created INT NOT NULL DEFAULT 0,
    incomplete_scans INT NOT NULL DEFAULT 0,
    summary VARCHAR(500) NULL,
    started_at DATETIME(6) NOT NULL,
    completed_at DATETIME(6) NOT NULL
);
