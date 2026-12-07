-- Add revocation operation tracking and initiator metadata to access_grants (ANSI SQL for MySQL + H2).
ALTER TABLE access_grants ADD COLUMN revocation_status VARCHAR(32) NOT NULL DEFAULT 'NONE';
ALTER TABLE access_grants ADD COLUMN revocation_initiator_type VARCHAR(40) NULL;
ALTER TABLE access_grants ADD COLUMN revocation_requested_by_user_id BIGINT NULL;
ALTER TABLE access_grants ADD COLUMN revocation_reason TEXT NULL;
ALTER TABLE access_grants ADD COLUMN revocation_task_id BIGINT NULL;
ALTER TABLE access_grants ADD COLUMN revocation_requested_at DATETIME(6) NULL;
ALTER TABLE access_grants ADD COLUMN revocation_idempotency_key VARCHAR(191) NULL;

ALTER TABLE access_grants ADD CONSTRAINT fk_grants_revocation_user
    FOREIGN KEY (revocation_requested_by_user_id) REFERENCES users (id) ON DELETE SET NULL;
ALTER TABLE access_grants ADD CONSTRAINT fk_grants_revocation_task
    FOREIGN KEY (revocation_task_id) REFERENCES provisioning_tasks (id) ON DELETE SET NULL;

-- Backfill historical REVOKED grants as COMPLETED revocation operations.
UPDATE access_grants SET revocation_status = 'COMPLETED' WHERE status = 'REVOKED';
