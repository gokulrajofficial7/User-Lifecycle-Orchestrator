-- Add nullable unique user_id FK on employees to bind EMPLOYEE user logins to their own employee record.
ALTER TABLE employees ADD COLUMN user_id BIGINT NULL;
ALTER TABLE employees ADD CONSTRAINT uq_employees_user_id UNIQUE (user_id);
ALTER TABLE employees ADD CONSTRAINT fk_employees_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL;

-- Backfill user_id for any existing employee whose email matches a user account (ANSI SQL for MySQL + H2).
UPDATE employees
SET user_id = (
    SELECT u.id FROM users u WHERE LOWER(u.email) = LOWER(employees.email)
)
WHERE user_id IS NULL
  AND EXISTS (
    SELECT 1 FROM users u WHERE LOWER(u.email) = LOWER(employees.email)
);
