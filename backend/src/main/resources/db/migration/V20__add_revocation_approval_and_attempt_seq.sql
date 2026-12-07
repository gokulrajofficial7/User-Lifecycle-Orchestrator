-- Link individual grant-removal approvals to target_grant_id and track monotonic revocation_attempt on access_grants.
ALTER TABLE approval_requests ADD COLUMN target_grant_id BIGINT NULL;
ALTER TABLE approval_requests ADD CONSTRAINT fk_approvals_target_grant
    FOREIGN KEY (target_grant_id) REFERENCES access_grants (id) ON DELETE SET NULL;

ALTER TABLE access_grants ADD COLUMN revocation_attempt INT NOT NULL DEFAULT 0;
