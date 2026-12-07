# ULO — REST API Reference

All protected endpoints require `Authorization: Bearer <JWT>` and return RFC 7807 `ProblemDetail` JSON on errors.

| Method | Path | Auth / Role | Purpose |
|---|---|---|---|
| `POST` | `/api/v1/auth/login` | Public (rate-limited) | Authenticate `HR_ADMIN` or `MANAGER`, returns JWT + user profile |
| `GET` | `/api/v1/auth/me` | Authenticated | Return current authenticated user profile |
| `GET` | `/api/v1/users/managers` | `HR_ADMIN` | List manager accounts for employee assignment |
| `POST` | `/api/v1/users/managers` | `HR_ADMIN` | Create a new `MANAGER` account |
| `GET` | `/api/v1/employees` | `HR_ADMIN`, `MANAGER` (scoped) | Paginated employee listing with `search`, `status`, `department`, `employmentType` |
| `POST` | `/api/v1/employees` | `HR_ADMIN`, `MANAGER` | Create employee in `DRAFT` status |
| `GET` | `/api/v1/employees/{id}` | `HR_ADMIN`, `MANAGER` (owner) | Get employee details |
| `PUT` | `/api/v1/employees/{id}` | `HR_ADMIN`, `MANAGER` (owner) | Update employee attributes (e.g. Mover role/department change) |
| `POST` | `/api/v1/employees/{id}/trigger` | `HR_ADMIN`, `MANAGER` (owner) | Evaluate policies and trigger `JOINER`, `MOVER`, or `LEAVER` |
| `GET` | `/api/v1/approvals` | `HR_ADMIN`, `MANAGER` (scoped) | List approval requests (`?status=`) |
| `GET` | `/api/v1/approvals/{id}` | `HR_ADMIN`, `MANAGER` (owner) | Get approval detail and simulated plan |
| `POST` | `/api/v1/approvals/{id}/approve` | `HR_ADMIN`, `MANAGER` (owner) | Approve pending request and dispatch provisioning tasks |
| `POST` | `/api/v1/approvals/{id}/reject` | `HR_ADMIN`, `MANAGER` (owner) | Reject pending request with optional reason |
| `POST` | `/api/v1/approvals/{id}/cancel` | `HR_ADMIN`, `MANAGER` (owner) | Cancel pending request |
| `GET` | `/api/v1/grants` | `HR_ADMIN`, `MANAGER` (scoped) | List persisted access grants (`?employeeId=&status=`) |
| `GET` | `/api/v1/provisioning/tasks` | `HR_ADMIN`, `MANAGER` (scoped) | List provisioning tasks |
| `POST` | `/api/v1/provisioning/run-due` | `HR_ADMIN`, `MANAGER` | Execute due `PENDING`/`FAILED_RETRYING` provisioning tasks |
| `POST` | `/api/v1/provisioning/tasks/{id}/retry` | `HR_ADMIN`, `MANAGER` (owner) | Retry a `FAILED_RETRYING` or `DEAD` task |
| `POST` | `/api/v1/provisioning/tasks/{id}/cancel` | `HR_ADMIN`, `MANAGER` (owner) | Cancel a pending task |
| `GET` | `/api/v1/policies` | `HR_ADMIN`, `MANAGER` | List access policies |
| `POST` | `/api/v1/policies` | `HR_ADMIN` | Create policy |
| `POST` | `/api/v1/policies/{id}/toggle` | `HR_ADMIN` | Enable/disable policy |
| `POST` | `/api/v1/policies/simulate` | `HR_ADMIN`, `MANAGER` | Read-only dry-run policy evaluation |
| `GET` | `/api/v1/integrations` | `HR_ADMIN`, `MANAGER` | List connector configs (`executionMode`: `REAL`/`SIMULATED`/`UNCONFIGURED`) |
| `PUT` | `/api/v1/integrations/{system}` | `HR_ADMIN` | Update non-secret connector settings |
| `POST` | `/api/v1/integrations/{system}/test` | `HR_ADMIN` | Test connector health |
| `GET` | `/api/v1/workflows` | `HR_ADMIN`, `MANAGER` (scoped) | List lifecycle workflow summaries from approvals + tasks |
| `GET` | `/api/v1/residue` | `HR_ADMIN`, `MANAGER` (scoped) | List post-offboarding access residue findings |
| `POST` | `/api/v1/residue/scan` | `HR_ADMIN` | Scan active grants on offboarded/expired employees |
| `POST` | `/api/v1/residue/{id}/resolve` | `HR_ADMIN` | Mark an `OPEN` residue finding as `RESOLVED` |
| `GET` | `/api/v1/reports/summary` | `HR_ADMIN`, `MANAGER` (scoped) | Live MySQL counts across employees, approvals, grants, tasks, connectors |
| `GET` | `/api/v1/audit/verify` | `HR_ADMIN` | Verify SHA-256 hash chain across `audit_logs` |
| `GET` | `/api/v1/audit/logs` | `HR_ADMIN` | Paginated, searchable audit log listing (`?page=&size=&action=&search=`) |
