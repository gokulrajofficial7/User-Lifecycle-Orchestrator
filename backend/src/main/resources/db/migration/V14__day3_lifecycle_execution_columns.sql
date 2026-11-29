ALTER TABLE approval_requests ADD COLUMN plan_json LONGTEXT NULL;
ALTER TABLE approval_requests ADD COLUMN plan_version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE approval_requests ADD COLUMN nonce VARCHAR(64) NULL;

ALTER TABLE provisioning_tasks ADD COLUMN plan_version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE provisioning_tasks ADD COLUMN params_json LONGTEXT NULL;
ALTER TABLE provisioning_tasks ADD COLUMN idempotency_key VARCHAR(128) NULL;
ALTER TABLE provisioning_tasks ADD COLUMN next_retry_at DATETIME(6) NULL;
ALTER TABLE provisioning_tasks ADD COLUMN locked_until DATETIME(6) NULL;
ALTER TABLE provisioning_tasks ADD CONSTRAINT uq_prov_tasks_idempotency_key UNIQUE (idempotency_key);

ALTER TABLE access_grants ADD COLUMN expires_at DATETIME(6) NULL;

ALTER TABLE integration_configs ADD COLUMN last_error VARCHAR(500) NULL;
