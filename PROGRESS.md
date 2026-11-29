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
