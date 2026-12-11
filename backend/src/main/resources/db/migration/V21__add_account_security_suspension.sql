-- Add separate account security suspension status and persisted token_version to users and employees.
ALTER TABLE users ADD COLUMN account_security_status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE users ADD COLUMN token_version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE users ADD COLUMN suspended_at DATETIME(6) NULL;
ALTER TABLE users ADD COLUMN suspended_by_user_id BIGINT NULL;
ALTER TABLE users ADD COLUMN suspension_reason TEXT NULL;
ALTER TABLE users ADD COLUMN reactivated_at DATETIME(6) NULL;
ALTER TABLE users ADD COLUMN reactivated_by_user_id BIGINT NULL;
ALTER TABLE users ADD COLUMN reactivation_reason TEXT NULL;

ALTER TABLE users ADD CONSTRAINT fk_users_suspended_by
    FOREIGN KEY (suspended_by_user_id) REFERENCES users (id) ON DELETE SET NULL;
ALTER TABLE users ADD CONSTRAINT fk_users_reactivated_by
    FOREIGN KEY (reactivated_by_user_id) REFERENCES users (id) ON DELETE SET NULL;

ALTER TABLE employees ADD COLUMN account_security_status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE employees ADD COLUMN suspended_at DATETIME(6) NULL;
ALTER TABLE employees ADD COLUMN suspended_by_name VARCHAR(150) NULL;
ALTER TABLE employees ADD COLUMN suspension_reason TEXT NULL;
ALTER TABLE employees ADD COLUMN reactivated_at DATETIME(6) NULL;
ALTER TABLE employees ADD COLUMN reactivated_by_name VARCHAR(150) NULL;
ALTER TABLE employees ADD COLUMN reactivation_reason TEXT NULL;
