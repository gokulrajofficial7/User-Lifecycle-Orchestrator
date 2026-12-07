# Security Model & Tamper-Evident Audit Chain

## Core Security Controls

1. **Tamper-Evident Audit Log (`audit_logs`):**
   - `audit_logs` intentionally omits foreign keys (`V7__create_audit_logs_table.sql`) so audit records survive entity updates and lifecycle transitions.
   - `seq = 1` is seeded as the genesis record with `prev_hash = 64x '0'`.
   - Every security-relevant action (login, logout, employee lifecycle trigger, approval decision, direct grant, revocation initiation, provisioning outcome, residue resolution) serializes a canonical JSON payload with secret redaction (`CanonicalJsonSerializer`) and computes:
     ```
     hash = SHA-256(prev_hash + canonical_payload + created_at)
     ```
   - `GET /api/v1/audit/verify` (restricted to `HR_ADMIN`) recomputes the entire chain from `seq = 1` and reports exact broken sequences if any database row was altered out-of-band.

2. **Secret & Token Hygiene:**
   - Single-use approval tokens store only their SHA-256 hex digest (`approval_requests.token_hash`), never plaintext tokens.
   - `provisioning_tasks` avoids persisting raw connector request/response payloads or bearer tokens.
   - `IntegrationService` masks/omits secret connector credentials in `GET /api/v1/integrations` responses.
   - Production/staging secrets (`JWT_SECRET`, `DB_PASSWORD`, `MAIL_PASSWORD`, connector tokens) are injected via environment variables (see `.env.example`), never hardcoded in source control.

3. **Standardized Error Handling:**
   - All API errors return RFC 7807 `ProblemDetail` payloads without leaking internal stack traces to clients.
