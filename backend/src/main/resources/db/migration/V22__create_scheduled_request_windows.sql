CREATE TABLE scheduled_request_windows (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    window_key VARCHAR(64) NOT NULL,
    scheduled_execute_at TIMESTAMP(6) NOT NULL,
    status VARCHAR(24) NOT NULL,
    selected_employee_id BIGINT NULL,
    selected_trigger VARCHAR(24) NULL,
    approval_request_id BIGINT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    executed_at TIMESTAMP(6) NULL,
    notes VARCHAR(500) NULL,
    CONSTRAINT uk_scheduled_request_windows_key UNIQUE (window_key)
);

-- Clean user-facing demo suffixes from seeded fictional employee/user display names
UPDATE users SET name = 'Meera Nair' WHERE name = 'Meera DemoEmployee';
UPDATE employees SET full_name = 'Meera Nair' WHERE full_name = 'Meera DemoEmployee';
UPDATE employees SET full_name = 'Aarav Sharma' WHERE full_name = 'Aarav DemoJoiner';
