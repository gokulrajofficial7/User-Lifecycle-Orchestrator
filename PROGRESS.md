# Backend Day 1 Progress

## Module 1 — Backend Foundation (`feature/day1-backend-foundation`)
- **Status**: Complete
- **Summary**:
  - Package-by-feature structure under `backend/src/main/java/com/ulo/` (`auth`, `users`, `employees`, `policies`, `approvals`, `provisioning`, `grants`, `connectors`, `audit`, `residue`, `analytics`, `integrations`, `licenses`, `notifications`, `common`).
  - Maven Wrapper (`./mvnw`), Spring Boot 3.4.1, Java 17 target, MySQL 8, Flyway, JJWT, Springdoc OpenAPI.
  - `application.yml` with `local` (H2 MySQL mode) and `prod` (MySQL 8) profiles, UTC timezone for JDBC/Hibernate/Jackson.
  - `CorrelationIdFilter`, `RequestLoggingFilter` (redacts query strings for `/public/approve`), `GlobalExceptionHandler` (RFC 7807 `ProblemDetail`), `SecurityConfig` (stateless JWT baseline, CORS, BCrypt).
  - Root `docker-compose.yml` (MySQL 8 + persistent named volume + backend service), `.env.example`, `backend/Dockerfile`, `.gitignore`.
- **Verification**: `./mvnw test` — 7/7 tests passed (`UloApplicationTests`).

## Module 2 — Database and Flyway (`feature/day1-database-flyway`)
- **Status**: Complete
- **Summary**:
  - Flyway migrations `V1`–`V10` (one table per migration) + `V11` secondary indexes under `backend/src/main/resources/db/migration/`:
    - `users`, `employees`, `policies`, `approval_requests`, `provisioning_tasks`, `access_grants`, `audit_logs` (no FKs, `LONGTEXT payload_json`, precomputed SHA-256 genesis row `seq=1`), `integration_configs`, `residue_findings`, `license_pools`.
  - `provisioning_tasks` omits `request_summary` and `response_summary`.
  - All PKs `BIGINT AUTO_INCREMENT`, all timestamps `DATETIME(6)` UTC.
  - Documentation added: `docs/ER_DIAGRAM.md` and `docs/DATABASE_DESIGN.md`.
  - Tests added: `FlywayMigrationTest` (verifies all 11 migrations, all 10 tables, omitted summary columns, genesis row) and `MySqlFlywayContainerIT` (Testcontainers MySQL 8.0, `disabledWithoutDocker = true`).
- **Verification**: `./mvnw clean test` — 11/11 tests passed (`FlywayMigrationTest` 4/4, `UloApplicationTests` 7/7). Note: `MySqlFlywayContainerIT` requires Docker daemon to run.

## Module 3A — Audit Hash Chain (`feature/day1-audit-chain`)
- **Status**: Complete
- **Summary**:
  - `AuditLog` JPA entity & `AuditLogRepository` with `SELECT ... ORDER BY seq DESC LIMIT 1 FOR UPDATE` (`findLatestForUpdate`).
  - `CanonicalJsonSerializer` with recursive key sorting and secret redaction (`password`, `secret`, `token`, `authorization`, `apikey`, `privatekey`, `credential` -> `"[REDACTED]"`).
  - `AuditHashUtil` implementing `SHA-256(prevHash + canonicalPayload + createdAt)` with UTC `yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'` microsecond precision.
  - `AuditService` with `record(...)`, `recordInNewTransaction(...)` (`REQUIRES_NEW`), and `verifyChain()`.
  - `AuditController` exposing `GET /api/v1/audit/verify` restricted to `HR_ADMIN` (`@PreAuthorize("hasRole('HR_ADMIN')")`).
  - Set JVM default timezone to UTC in `UloApplication`.
- **Verification**: `./mvnw test` — 18/18 tests passed (`AuditServiceTest` 7/7, `FlywayMigrationTest` 4/4, `UloApplicationTests` 7/7).
