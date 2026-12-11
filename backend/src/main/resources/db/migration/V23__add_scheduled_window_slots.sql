ALTER TABLE scheduled_request_windows ADD COLUMN window_bucket VARCHAR(48) NULL;
ALTER TABLE scheduled_request_windows ADD COLUMN slot_index INT NOT NULL DEFAULT 0;
ALTER TABLE scheduled_request_windows ADD COLUMN target_slots INT NOT NULL DEFAULT 1;

CREATE INDEX idx_scheduled_request_windows_bucket ON scheduled_request_windows (window_bucket);
