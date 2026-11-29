CREATE INDEX idx_employees_status ON employees (status);
CREATE INDEX idx_employees_manager ON employees (manager_id);
CREATE INDEX idx_employees_department ON employees (department);

CREATE INDEX idx_policies_active_system ON policies (active, target_system);

CREATE INDEX idx_approvals_employee_status ON approval_requests (employee_id, status);
CREATE INDEX idx_approvals_approver_status ON approval_requests (approver_user_id, status);

CREATE INDEX idx_prov_tasks_employee_status ON provisioning_tasks (employee_id, status);
CREATE INDEX idx_prov_tasks_status ON provisioning_tasks (status);

CREATE INDEX idx_grants_employee_status ON access_grants (employee_id, status);

CREATE INDEX idx_audit_entity ON audit_logs (entity_type, entity_id);
CREATE INDEX idx_audit_actor_created ON audit_logs (actor, created_at);

CREATE INDEX idx_residue_status_severity ON residue_findings (status, severity);
