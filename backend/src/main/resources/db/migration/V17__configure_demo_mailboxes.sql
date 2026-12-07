-- Align demo operator mailboxes and seed the demo employee recipient mailbox without duplicating records or altering IDs/hashes.

UPDATE users
SET email = 'orchestrator.hr.demo@gmail.com'
WHERE email = 'hr.admin@technova.example'
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT id FROM users WHERE email = 'orchestrator.hr.demo@gmail.com') AS existing_hr
  );

UPDATE users
SET email = 'orchestrator.manager.demo@gmail.com'
WHERE email = 'manager@technova.example'
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT id FROM users WHERE email = 'orchestrator.manager.demo@gmail.com') AS existing_mgr
  );

INSERT INTO employees (
    employee_code,
    full_name,
    email,
    department,
    job_title,
    employment_type,
    manager_id,
    status,
    start_date,
    location,
    plan_version,
    created_at,
    updated_at
)
SELECT
    'TN-DEMO-01',
    'Meera DemoEmployee',
    'orchestrator.employee.demo@gmail.com',
    'Engineering',
    'Software Engineer',
    'FULL_TIME',
    (SELECT id FROM users WHERE role = 'MANAGER' ORDER BY id ASC LIMIT 1),
    'DRAFT',
    CURRENT_DATE,
    'Bengaluru',
    0,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP
WHERE NOT EXISTS (
    SELECT 1 FROM employees WHERE email = 'orchestrator.employee.demo@gmail.com'
);
