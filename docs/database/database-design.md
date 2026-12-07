# Database Design (`ulo_db`)

- **Engine:** MySQL 8.0 (`utf8mb4`, `utf8mb4_unicode_ci`, UTC `+00:00`)
- **Schema Management:** Flyway migrations `V1` through `V20` (`backend/src/main/resources/db/migration/`)
- **Primary Keys & Timestamps:** `BIGINT AUTO_INCREMENT` (`seq` on `audit_logs`, `id` on all other tables); `DATETIME(6)` in UTC.

## Flyway Migration Inventory (`V1`–`V20`)

| Version | File | Purpose |
|---|---|---|
| `V1` | `V1__create_users_table.sql` | `users` — login accounts (`HR_ADMIN`, `MANAGER`, later `EMPLOYEE`) |
| `V2` | `V2__create_employees_table.sql` | `employees` — lifecycle subjects, department, title, manager reference |
| `V3` | `V3__create_policies_table.sql` | `policies` — entitlement rules per department/title/system |
| `V4` | `V4__create_approval_requests_table.sql` | `approval_requests` — JML, access request, and removal approvals |
| `V5` | `V5__create_provisioning_tasks_table.sql` | `provisioning_tasks` — transactional outbox & retry queue |
| `V6` | `V6__create_access_grants_table.sql` | `access_grants` — active, provisioning, and revoked entitlements |
| `V7` | `V7__create_audit_logs_table.sql` | `audit_logs` — tamper-evident SHA-256 hash chain + genesis row (`seq=1`) |
| `V8` | `V8__create_integration_configs_table.sql` | `integration_configs` — non-secret connector config & health state |
| `V9` | `V9__create_residue_findings_table.sql` | `residue_findings` — post-offboarding orphaned access detections |
| `V10` | `V10__create_license_pools_table.sql` | `license_pools` — seat capacity & cost tracking per system |
| `V11` | `V11__create_indexes.sql` | Secondary indexes for status, manager, entity, and audit lookups |
| `V12`–`V14` | `V12`–`V14` | Day 2 & Day 3 employee, policy, and lifecycle execution columns |
| `V15` | `V15__create_notifications_table.sql` | `notifications` — per-user notifications and read state |
| `V16` | `V16__create_password_reset_otps_table.sql` | `password_reset_otps` — single-use OTPs for password recovery |
| `V17` | `V17__configure_demo_mailboxes.sql` | Demo mailbox configuration for local/demo verification |
| `V18` | `V18__add_employee_console_role_and_user_mapping.sql` | Adds `EMPLOYEE` login role and `employees.user_id` mapping |
| `V19` | `V19__add_access_revocation_tracking.sql` | Adds `revocation_status`, `revocation_initiator`, reason, and timestamps |
| `V20` | `V20__add_revocation_approval_and_attempt_seq.sql` | Links revocation approval workflows and monotonic `attempt_seq` |

For the full column-level ER diagram, see [ER_DIAGRAM.md](../ER_DIAGRAM.md).
