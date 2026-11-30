# ULO Security Test Matrix

| Threat / Control | Endpoint / Component | Expected Role | Expected Ownership | Expected Result | Test File |
|---|---|---|---|---|---|
| Tampered / Expired / Wrong-Issuer / Wrong-Audience JWT | `GET /api/v1/auth/me` | Any | N/A | `401 Unauthorized` | `SecurityHardeningTest` |
| Logged-out JWT Replay | `POST /api/v1/auth/logout` -> `GET /api/v1/auth/me` | Authenticated | Token owner | `204` then `401 Unauthorized` | `SecurityHardeningTest` |
| Login Brute Force | `POST /api/v1/auth/login` | Public | Client IP + email | `429 Too Many Requests` after 5 failures | `AuthAndRbacTest` |
| Cross-Manager BOLA (Read / Trigger) | `GET/POST /api/v1/employees/{id}*` | `MANAGER` | Different manager | `403 Forbidden` | `SecurityHardeningTest`, `EmployeeControllerTest` |
| Vertical Privilege Escalation | `GET /api/v1/integrations`, `/api/v1/users/managers`, `/api/v1/audit/verify` | `MANAGER` | N/A | `403 Forbidden` | `SecurityHardeningTest`, `AuthAndRbacTest` |
| SSRF via Integration Base URL | `PUT /api/v1/integrations/{system}` | `HR_ADMIN` | Global config | `400 Bad Request` on `169.254.169.254` / `127.0.0.1` | `SecurityHardeningTest` |
| Security Headers (`CSP`, `Referrer-Policy`, `XFO`, `XCTO`) | `GET /api/v1/auth/me` | Authenticated | N/A | All headers present | `SecurityHardeningTest` |
| Disallowed CORS Origin | `OPTIONS /api/v1/employees` | Public preflight | Evil origin | `403 Forbidden` | `SecurityHardeningTest` |
| SQL Injection / Malformed JSON | `GET /api/v1/employees?search=...`, `POST /api/v1/employees` | `HR_ADMIN` | N/A | Safely parameterized `200` / clean `400` | `SecurityHardeningTest` |
| Excessive Lifecycle Trigger Abuse | `POST /api/v1/employees/{id}/trigger` | `MANAGER` | Owning manager | `429 Too Many Requests` after 20 requests | `SecurityHardeningTest` |
| Audit Hash-Chain Tamper Detection | `AuditService.verifyChain()` | `HR_ADMIN` | Global audit | Detects modified row | `AuditServiceTest` |
