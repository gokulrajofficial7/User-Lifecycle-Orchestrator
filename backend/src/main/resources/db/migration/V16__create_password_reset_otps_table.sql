CREATE TABLE password_reset_otps (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    otp_hash VARCHAR(128) NOT NULL,
    reset_token_hash VARCHAR(128) NULL,
    expires_at DATETIME(6) NOT NULL,
    reset_token_expires_at DATETIME(6) NULL,
    attempts INT NOT NULL DEFAULT 0,
    max_attempts INT NOT NULL DEFAULT 5,
    resend_after DATETIME(6) NOT NULL,
    verified_at DATETIME(6) NULL,
    consumed_at DATETIME(6) NULL,
    invalidated_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_password_reset_otps_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_password_reset_otps_user_created
    ON password_reset_otps (user_id, created_at);

CREATE INDEX idx_password_reset_otps_token_hash
    ON password_reset_otps (reset_token_hash);
