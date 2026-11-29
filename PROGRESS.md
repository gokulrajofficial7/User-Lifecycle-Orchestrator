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

## Module 3 — Authentication and RBAC (`feature/day1-auth-rbac`)
- **Status**: Complete
- **Summary**:
  - `com.ulo.users`: `Role` (`HR_ADMIN`, `MANAGER`), `User` JPA entity, `UserRepository`.
  - `com.ulo.auth`:
    - `POST /api/v1/auth/login` & `GET /api/v1/auth/me` matching the exact auth contract.
    - `JwtService` (JJWT, HS512/HMAC-SHA, issuer validation, production startup check requiring `JWT_SECRET` >= 32 bytes) & `JwtAuthenticationFilter`.
    - `LoginRateLimiter` (bounded, concurrency-safe fixed-window rate limiter returning RFC 7807 `429`).
    - `AdminBootstrapRunner` (idempotent `HR_ADMIN` bootstrap from `BOOTSTRAP_ADMIN_*` env vars, fails in `prod` if missing when no `HR_ADMIN` exists, no default password).
    - `AccessControlService` (`@accessControl.isManagerOfEmployee(...)` for manager-ownership RBAC).
    - Auth event auditing via `AuditService` (`AUTH_LOGIN_SUCCESS`, `AUTH_LOGIN_FAILED` / `AUTH_LOGIN_RATE_LIMITED` in `REQUIRES_NEW` tx).
- **Verification**: `./mvnw test` — 26/26 tests passed (`AuthAndRbacTest` 8/8, `AuditServiceTest` 7/7, `FlywayMigrationTest` 4/4, `UloApplicationTests` 7/7).


# Backend Day 2 Progress

## Module 1 — Employee Domain and API (`feature/day2-employees`)
- **Status**: DONE
- **Commit**: `051aeca`
- **Files Changed**:
  - `backend/src/main/resources/db/migration/V12__day2_employees_columns.sql`
  - `backend/src/main/java/com/ulo/employees/*` (`Employee`, `EmployeeStatus`, `EmploymentType`, `EmployeeRepository`, `EmployeeSpecifications`, `EmployeeRequest`, `EmployeeResponse`, `EmployeeService`, `EmployeeController`)
  - `backend/src/main/java/com/ulo/common/dto/PagedResponse.java`
  - `backend/src/main/java/com/ulo/auth/AccessControlService.java`
  - `backend/src/main/java/com/ulo/{approvals,provisioning,grants,residue}/*Ref*.java`
  - `backend/src/test/java/com/ulo/employees/EmployeeControllerTest.java`, `backend/src/test/java/com/ulo/FlywayMigrationTest.java`
- **Commands & Results**: `./mvnw.cmd clean test` -> `BUILD SUCCESS` (31/31 tests passed).
- **Known Gaps**: None.
- **Next Step**: Module 2 — Manager User Management.

## Module 2 — Manager User Management (`feature/day2-manager-management`)
- **Status**: DONE
- **Commit**: `7d601f6`
- **Files Changed**:
  - `backend/src/main/java/com/ulo/users/UserRepository.java`
  - `backend/src/main/java/com/ulo/users/ManagerCreateRequest.java`
  - `backend/src/main/java/com/ulo/users/ManagerResponse.java`
  - `backend/src/main/java/com/ulo/users/ManagerService.java`
  - `backend/src/main/java/com/ulo/users/ManagerController.java`
  - `backend/src/test/java/com/ulo/users/ManagerControllerTest.java`
- **Commands & Results**: `./mvnw.cmd test` -> `BUILD SUCCESS` (34/34 tests passed).
- **Known Gaps**: None.
- **Next Step**: Module 3 — Policy Engine.

## Module 3 — Policy Engine (`feature/day2-policy-engine`)
- **Status**: DONE
- **Commit**: `d1c602d`
- **Files Changed**:
  - `backend/src/main/resources/db/migration/V13__day2_policies_columns.sql`
  - `backend/src/main/java/com/ulo/policies/*` (`Policy`, `PolicyRepository`, `PolicyTrigger`, `PolicyField`, `PolicyOperator`, `PolicyApp`, `PolicyActionType`, `PolicyCondition`, `PolicyConditions`, `PolicyAction`, `PolicyRequest`, `PolicyResponse`, `PolicySimulationRequest`, `PolicySimulationResponse`, `PolicyValidator`, `PolicyEvaluationService`)
  - `backend/src/test/java/com/ulo/policies/PolicyEvaluationServiceTest.java`, `backend/src/test/java/com/ulo/FlywayMigrationTest.java`
- **Commands & Results**: `./mvnw.cmd test -Dtest=PolicyEvaluationServiceTest` -> `BUILD SUCCESS` (3/3 tests passed).
- **Known Gaps**: None.
- **Next Step**: Module 4 — Policy API and Audit.

## Module 4 — Policy API and Audit (`feature/day2-policy-api`)
- **Status**: DONE
- **Commit**: `c17448b`
- **Files Changed**:
  - `backend/src/main/java/com/ulo/policies/PolicyService.java`
  - `backend/src/main/java/com/ulo/policies/PolicyController.java`
  - `backend/src/main/java/com/ulo/common/exception/GlobalExceptionHandler.java`
  - `backend/src/main/resources/application.yml`
  - `backend/src/test/java/com/ulo/policies/PolicyControllerTest.java`
- **Commands & Results**: `./mvnw.cmd clean verify` -> `BUILD SUCCESS` (Surefire: 40/40 passed; Failsafe `MySqlFlywayContainerIT`: 1 skipped because Docker Desktop daemon is not running).
- **Known Gaps**: Live MySQL 8 Testcontainers run (`MySqlFlywayContainerIT`) skipped until Docker Desktop daemon is started.
- **Next Step**: Day 3 (after user approval).
