# ULO — Production Deployment Guide & Architecture

## 1. Selected Hosting Architecture (Low-Cost / Student-Friendly)

| Component | Recommended Provider | Free Tier & Limitations |
|---|---|---|
| **React Frontend** | **Vercel (Hobby)** | $0/month (non-commercial personal/academic projects); 100 GB bandwidth/mo; requires `frontend/vercel.json` SPA rewrite for client-side React Router routes. |
| **Spring Boot Backend** | **Render (Free Web Service, Docker)** | $0/month; 750 free instance hours/mo; spins down after 15 minutes of inactivity (~50–60s cold start); stateless filesystem (all state must live in MySQL). Upgrade to Starter ($7/mo) to eliminate cold starts. |
| **Production MySQL** | **TiDB Cloud Starter (MySQL-compatible)** or **Railway / Aiven Managed MySQL** | TiDB Cloud Starter: $0/month up to 25 GiB storage and 250M RUs/mo over MySQL wire protocol (TLS required). Aiven retired its free MySQL tier (Developer plan starts at $5/mo). Railway Free gives $5/mo usage credit (24/7 DBs exhaust credit quickly). |
| **HTTPS / TLS** | **Provider-Managed TLS** | Automatic HTTPS certificates on Vercel and Render; TLS connection string (`useSSL=true`) on managed MySQL. |

> **Important:** Never expose your local MySQL `ulo_db` (`127.0.0.1:3306`) directly to the public internet. Always use a separate, TLS-protected managed MySQL database for production.

---

## 2. Deployment Artifacts Prepared in Repository

- [backend/Dockerfile](../backend/Dockerfile): Multi-stage Docker build (`eclipse-temurin:17-jdk-alpine` builder running `./mvnw -B -DskipTests package`, copying JAR to `eclipse-temurin:17-jre-alpine` non-root `ulo` user, binding `-Dserver.port=${PORT:-8080}`, and healthchecking `/api/v1/health`).
- [backend/src/main/resources/application-prod.yml](../backend/src/main/resources/application-prod.yml): Enables `server.shutdown: graceful`, `spring.jpa.hibernate.ddl-auto: validate`, `spring.flyway.enabled: true`, disables H2 console and Swagger/OpenAPI docs in production, and restricts `/actuator/health` details (`when-authorized`).
- [render.yaml](../render.yaml): Blueprint for Render Docker web service (`healthCheckPath: /api/v1/health`, `SPRING_PROFILES_ACTIVE=prod`, `ULO_CONNECTORS_SIMULATED_MODE=true`).
- [frontend/vercel.json](../frontend/vercel.json): SPA fallback rewrite (`/(.*) -> /index.html`) so browser refreshes on `/dashboard`, `/people`, `/approvals`, `/access`, `/policies`, `/integrations`, `/audit` succeed without 404.

---

## 3. Required Production Environment Variables (Names Only)

### Backend (Render / Container Secret Settings)
| Variable | Purpose | Notes |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | Active Spring profile | Set to `prod` |
| `DB_URL` | Managed MySQL JDBC URL | Include TLS parameters and `serverTimezone=UTC` |
| `DB_USERNAME` | Dedicated DB username | Minimum required privileges on production schema |
| `DB_PASSWORD` | Dedicated DB password | Store only in provider secret settings |
| `JWT_SECRET` | HMAC-SHA signing secret | Cryptographically random, >= 32 bytes (64+ chars recommended) |
| `CORS_ALLOWED_ORIGINS` | Allowed frontend origin | Exact HTTPS Vercel URL (e.g. `https://<your-app>.vercel.app`), never `*` |
| `ULO_CONNECTORS_SIMULATED_MODE` | Connector simulation toggle | Keep `true` unless live sandbox tokens are intentionally configured |
| `ULO_PROVISIONING_WORKER_ENABLED` | Background outbox worker | `true` |
| `ULO_PROVISIONING_IMMEDIATE_DISPATCH_ENABLED` | Immediate post-commit dispatch | `true` |
| `ULO_REQUEST_GENERATOR_ENABLED` | Scheduled demo request generator | `false` (or `true` only if periodic demo requests are desired) |
| `DEMO_SEED_ENABLED` | Controlled initial demo seeding | Set `true` only for initial one-time seeding with `DEMO_ADMIN_PASSWORD` / `DEMO_MANAGER_PASSWORD`, then set `false` |
| `DEMO_ADMIN_PASSWORD` / `DEMO_MANAGER_PASSWORD` | One-time demo account passwords | Supply via secret settings for initial seed only; never commit or document plaintext values |

### Frontend (Vercel Build-Time Environment Variables)
| Variable | Purpose | Notes |
|---|---|---|
| `VITE_API_BASE_URL` | Public HTTPS backend URL | Exact Render backend URL (no trailing slash, no `localhost`, no secrets) |

---

## 4. Step-by-Step Deployment Procedure

1. **Provision Managed MySQL:** Create a TiDB Cloud Starter cluster (or managed MySQL 8.0+ database), create the `ulo_db` schema and dedicated user, and note the TLS JDBC URL.
2. **Deploy Backend on Render:** Connect `https://github.com/gokulrajofficial7/User-Lifecycle-Orchestrator` (`ui/enterprise-premium-transformation`) using [render.yaml](../render.yaml), configure all `sync: false` secrets, and deploy.
3. **Verify Backend & Flyway `V1`–`V25`:** Confirm `/api/v1/health` returns `{"status":"UP","ready":true,"profile":"prod","database":"UP"}` and `flyway_schema_history` shows `V1`–`V25` applied (`execution_mode` present on `provisioning_tasks` and `access_grants`).
4. **One-Time Demo Account Setup:** If starting from an empty production DB, temporarily set `DEMO_SEED_ENABLED=true` with strong `DEMO_ADMIN_PASSWORD` and `DEMO_MANAGER_PASSWORD` in Render secrets, redeploy once, verify login, then set `DEMO_SEED_ENABLED=false`.
5. **Deploy Frontend on Vercel:** Import the repository in Vercel with **Root Directory** = `frontend`, **Framework Preset** = `Vite`, set `VITE_API_BASE_URL` to the Render HTTPS URL, and deploy.
6. **Lock CORS & Verify End-to-End:** Update `CORS_ALLOWED_ORIGINS` on Render to the exact Vercel HTTPS URL, redeploy/restart backend, and verify `HR_ADMIN` and `MANAGER` login, `/people`, `/approvals`, `/access` (`SIMULATED_ASSIGNED` / `SIMULATED`), `/audit`, browser refresh, and restart persistence.

---

## 5. Recovery & Redeployment

- **Redeploy Backend:** Trigger a manual deploy or push to `ui/enterprise-premium-transformation` on GitHub; Flyway validates `V1`–`V25` checksums automatically (`validate-on-migrate: true`) without dropping data.
- **Database Safety:** Never run `flyway:clean` or `DROP TABLE` in production. Always take a provider snapshot/backup before applying schema changes.
