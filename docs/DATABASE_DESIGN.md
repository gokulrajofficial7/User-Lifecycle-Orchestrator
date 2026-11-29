# Database Design — Enterprise User Lifecycle Orchestrator

## Conventions
- **Database Engine**: MySQL 8.0 (`utf8mb4`, `utf8mb4_unicode_ci`, UTC timezone `+00:00`)
- **Migration Tool**: Flyway (`V1` through `V11` under `backend/src/main/resources/db/migration/`)
- **Primary Keys**: `BIGINT AUTO_INCREMENT` on all tables (`seq` on `audit_logs`, `id` on all other tables)
- **Timestamps**: `DATETIME(6)` stored in UTC
- **No Seeded Users or Employees**: Only the `audit_logs` genesis row (`seq = 1`) is seeded in migrations.

## Migration Inventory

| Version | File | Table / Purpose |
|---------|------|-----------------|
| V1 | `V1__create_users_table.sql` | `users` — Login-capable accounts (`HR_ADMIN`, `MANAGER`) |
| V2 | `V2__create_employees_table.sql` | `employees` — Lifecycle subjects (never log in) |
| V3 | `V3__create_policies_table.sql` | `policies` — Entitlement rules per department/title/system |
| V4 | `V4__create_approval_requests_table.sql` | `approval_requests` — Joiner/Mover/Leaver approval workflows |
| V5 | `V5__create_provisioning_tasks_table.sql` | `provisioning_tasks` — Connector execution queue & status |
| V6 | `V6__create_access_grants_table.sql` | `access_grants` — Active/revoked entitlements per employee |
| V7 | `V7__create_audit_logs_table.sql` | `audit_logs` — Tamper-evident hash chain + genesis row (`seq=1`) |
| V8 | `V8__create_integration_configs_table.sql` | `integration_configs` — Connected system settings & health |
| V9 | `V9__create_residue_findings_table.sql` | `residue_findings` — Orphaned/unrevoked access detections |
| V10 | `V10__create_license_pools_table.sql` | `license_pools` — Seat & cost tracking per system/SKU |
| V11 | `V11__create_indexes.sql` | Secondary indexes for status, manager, entity, and audit queries |

## Security & Architectural Notes
1. **`audit_logs` Isolation**: `audit_logs` intentionally has **no foreign keys** so that audit history remains immutable and independent of entity lifecycle changes.
2. **Genesis Row (`seq = 1`)**: Precomputed with `prev_hash = 64x '0'`, `payload_json = '{"event":"genesis","version":"1.0"}'`, `created_at = '2026-01-01 00:00:00.000000'` (`2026-01-01T00:00:00.000000Z`), and `hash = 'e2dda1cb626ea531659260d19449058e0b67d24ff0cca4d11b3642795842dc0c'`.
3. **`provisioning_tasks` Payload Minimization**: `provisioning_tasks` intentionally omits `request_summary` and `response_summary` columns to avoid storing sensitive connector payloads or tokens in task rows.
4. **Approval Token Security**: `approval_requests.token_hash` stores a SHA-256 hex digest of single-use approval tokens rather than raw tokens.
