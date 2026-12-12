ALTER TABLE provisioning_tasks ADD COLUMN execution_mode VARCHAR(32) NULL;
ALTER TABLE access_grants ADD COLUMN execution_mode VARCHAR(32) NULL;
