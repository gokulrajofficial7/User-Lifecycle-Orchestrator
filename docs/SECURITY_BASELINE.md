# ULO Project-Specific Security Baseline Plan

**Version**: 1.0  
**Standards Referenced**:
- **OWASP Top 10:2025** (`https://owasp.org/Top10/`): `A01:2025` Broken Access Control (includes SSRF), `A02:2025` Security Misconfiguration, `A03:2025` Software Supply Chain Failures, `A04:2025` Cryptographic Failures, `A05:2025` Injection, `A06:2025` Insecure Design, `A07:2025` Authentication Failures, `A08:2025` Software or Data Integrity Failures, `A09:2025` Security Logging and Alerting Failures, `A10:2025` Mishandling of Exceptional Conditions.
- **OWASP ASVS v4.0.3** (used strictly as a verification checklist reference — **NOT** an ASVS certification claim).
- **India Digital Personal Data Protection Act, 2023 (DPDPA) & DPDP Rules, 2025** (`meity.gov.in`, `G.S.R. 846(E)`): Phased rollout (Nov 14, 2025 -> Nov 14, 2026 -> full operationalization May 14, 2027). Technical controls below support data minimization and security safeguards; they do **not** constitute legal compliance certification.

---

## 1. Threat Model

- **Assets**: `users` credentials/JWT signing key (`JWT_SECRET`), `employees` PII/identity mappings (`work_email`, `github_username`, `discord_id`), `approval_requests`, `provisioning_tasks`, `access_grants`, `audit_logs` hash chain, `integration_configs` & external connector env tokens (`GITHUB_TOKEN`, `DISCORD_BOT_TOKEN`, `SLACK_BOT_TOKEN`, `SMTP_*`).
- **Trust Boundaries**: (1) Public Internet / Browser <-> Spring Boot API (`/api/v1/**`, `/public/**`), (2) `HR_ADMIN` vs `MANAGER` tenant-scoped ownership boundary, (3) Backend <-> MySQL 8, (4) Backend <-> External SaaS Connectors (GitHub/Discord/Slack/Email).
- **Attackers**: Unauthenticated external attacker, compromised `MANAGER` attempting horizontal/vertical escalation, compromised `HR_ADMIN` or misconfigured `IntegrationConfig` attempting SSRF, supply-chain attacker via npm/Maven dependencies.
- **Abuse Cases (12)**:
  1. Brute-force credential stuffing against `/api/v1/auth/login`.
  2. Tampered, expired, or wrong-issuer/audience JWT replayed against protected endpoints.
  3. Logged-out JWT replayed before 1h expiration.
  4. `MANAGER` accessing/mutating another manager's employee, approval, provisioning task, or access grant (BOLA / `A01:2025`).
  5. `MANAGER` escalating privileges to `HR_ADMIN`-only endpoints (`/users/managers`, `/audit/verify`, `/integrations`, `/policies` write, `/provisioning/run-due`).
  6. Unauthenticated access to `/swagger-ui/**`, `/api-docs/**`, or `/h2-console/**` in production (`A02:2025`).
  7. SSRF via `IntegrationConfig.baseUrl` pointing to `127.0.0.1`, `169.254.169.254`, or RFC1918 internal hosts triggered by `/integrations/{system}/test` (`A01:2025`).
  8. Automated abuse/spamming of `/employees/{id}/trigger`, `/approvals/{id}/approve`, `/provisioning/tasks/{id}/retry`, or `/employees` search.
  9. SQL injection or XSS payload injection in employee names, departments, or search queries (`A05:2025`).
  10. Secret leakage in `audit_logs`, HTTP error responses (`500`), or logs (`Authorization` headers / connector tokens).
  11. Supply-chain compromise via unpatched `npm` packages or unpinned CI/CD workflows (`A03:2025`).
  12. Tampering with `audit_logs` rows to hide unauthorized provisioning (`A08:2025` / `A09:2025`).

---

## 2. Prioritized Control Catalogue (P0 / P1 / P2)

| ID | Category & Control | OWASP 2025 / ASVS Ref | Priority | Current Status | Implementation Plan | Files Affected | Proving Test |
|---|---|---|---|---|---|---|---|
| **C-01** | Restrict `/swagger-ui/**`, `/api-docs/**`, `/h2-console/**` to `local`/`dev` profile (deny in `prod`) | `A02:2025` / ASVS 14.2 | **P0** | PARTIAL | Gate Swagger/H2 `permitAll` behind non-`prod` profile check in `SecurityConfig` and disable `springdoc` in `application-prod.yml`. | `SecurityConfig.java`, `application-prod.yml` | `SecurityHardeningTest` |
| **C-02** | SSRF protection on `IntegrationConfig.baseUrl` (HTTPS/HTTP scheme check + block loopback, link-local, site-local, metadata IPs) | `A01:2025` / ASVS 12.6 | **P0** | NOT FOUND | Add `UrlSafetyValidator` invoked on `IntegrationService.updateIntegration` and before connector test execution. | `IntegrationService.java`, `UrlSafetyValidator.java` | `SecurityHardeningTest` |
| **C-03** | Remediate `npm audit` critical/high vulnerabilities without breaking Vite/React 18 | `A03:2025` / ASVS 14.2 | **P0** | PARTIAL (15 vulns) | Run `npm audit fix` (safe semver fixes) and re-verify `npm audit` + full frontend test/build suite. | `frontend/package-lock.json` | `npm audit`, `npm run test`, `npm run build` |
| **C-04** | Add `Content-Security-Policy`, `Referrer-Policy`, and explicit CORS `allowedHeaders` allowlist | `A02:2025` / ASVS 14.4 | **P1** | PARTIAL | Configure CSP (`default-src 'self'`), `Referrer-Policy: strict-origin-when-cross-origin`, and explicit CORS headers (`Authorization, Content-Type, X-Correlation-ID`). | `SecurityConfig.java` | `SecurityHardeningTest` |
| **C-05** | JWT `aud` claim validation + in-memory bounded token revocation on `POST /api/v1/auth/logout` | `A07:2025` / ASVS 3.5 | **P1** | PARTIAL | Add `aud` (`ulo-api`) + `jti` to `JwtService`, validate `aud` & revocation blocklist in `JwtAuthenticationFilter`, add `/api/v1/auth/logout`. | `JwtService.java`, `JwtProperties.java`, `JwtAuthenticationFilter.java`, `AuthController.java` | `SecurityHardeningTest` |
| **C-06** | Rate limiting on high-risk authenticated endpoints (`trigger`, `approve/reject`, `retry`, `employees` search) | `A06:2025` / ASVS 11.1 | **P1** | PARTIAL (login only) | Add bounded concurrency-safe `ApiRateLimiter` (documenting single-instance in-memory limitation) for sensitive lifecycle/search endpoints returning `429`. | `ApiRateLimiter.java`, `EmployeeController.java`, `ApprovalController.java`, `ProvisioningController.java` | `SecurityHardeningTest` |
| **C-07** | Comprehensive negative security test suite (tampered/expired/wrong-issuer/wrong-aud JWT, cross-manager BOLA, SQLi/XSS, headers, logout revocation) | `A01`, `A05`, `A07` | **P1** | PARTIAL | Add `SecurityHardeningTest.java` using real `MockMvc` + Spring Security filter chain (no security mocks). | `SecurityHardeningTest.java` | `./mvnw.cmd clean verify` |
| **C-08** | CI security & quality workflow + Dependabot | `A03:2025` | **P1** | NOT FOUND | Add `.github/workflows/ci.yml` (pinned action SHAs/versions, least-privilege `permissions: read-all`, Maven verify, Vite test/build, `npm audit`) and `.github/dependabot.yml`. | `.github/workflows/ci.yml`, `.github/dependabot.yml` | YAML inspection |
| **C-09** | Harden `docker-compose.yml` port bindings (`127.0.0.1`) & document TLS/backup procedures | `A02:2025` | **P1** | PARTIAL | Bind `127.0.0.1:3306` in `docker-compose.yml` by default and document MySQL TLS & backup/restore in `SECURITY_IMPLEMENTATION.md`. | `docker-compose.yml` | `docker compose config` (if available) |
| **C-10** | Token storage trade-off documentation & DPDP privacy minimization alignment | DPDP Act 2023 | **P2** | PARTIAL | Document `sessionStorage` vs `HttpOnly` cookie trade-offs and employee data minimization/retention in `SECURITY_IMPLEMENTATION.md`. | `docs/SECURITY_IMPLEMENTATION.md` | Documentation review |

---

## 3. Proportionality & Honest Limitations

- **Proportionality**: ULO is a single-tenant student/startup-scale application. Controls remain simple and self-contained (in-memory bounded rate limiter and `jti` revocation cache instead of external Redis clusters, standard Spring Security headers instead of custom WAFs).
- **Honest Limitations**:
  - In-memory rate limiting and token revocation are per-JVM-instance and reset on restart.
  - This baseline does **not** guarantee 100% security, zero vulnerabilities, or legal DPDP/ASVS certification.
  - Live MySQL 8 container verification and live SaaS connector verification remain dependent on Docker Desktop and provider credentials.

---

## 4. Open Security Decisions (Max 5)

1. **JWT Storage (`sessionStorage` vs `HttpOnly` Cookie)**: *Default*: Keep `sessionStorage` + `Bearer` header with strict CSP and `POST /api/v1/auth/logout` server-side `jti` revocation so existing API clients and tests remain compatible without CSRF cookie complexity.
2. **In-Memory Rate Limiter**: *Default*: Bounded `ConcurrentHashMap` per instance; upgrade to Redis only if horizontal multi-replica scaling is added later.
3. **Swagger UI in Production**: *Default*: Disabled in `prod` profile (`springdoc.api-docs.enabled=false`, `springdoc.swagger-ui.enabled=false`).
