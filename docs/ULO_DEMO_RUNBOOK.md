# ULO — Beginner-Friendly Student Demo Runbook

## 1. Prerequisites
- **Java:** JDK 21 (Maven Wrapper `backend\mvnw.cmd` is included; no separate Maven install needed)
- **Node.js:** v22+ with `npm`
- **Database:** MySQL Server (`MySQL97` Windows service running on `127.0.0.1:3306`)

## 2. Verify MySQL Is Running & Database Exists
Open PowerShell and run:
```powershell
Get-Service MySQL*
& "C:\Program Files\MySQL\MySQL Server 9.7\bin\mysql.exe" -u ulo_user -pulo_pass -h 127.0.0.1 -P 3306 ulo_db -e "SHOW TABLES;"
```
*(If `ulo_db` was not yet created on a fresh machine, create `ulo_db` and `ulo_user` as `root` first.)*

## 3. Start the Backend (Terminal 1)
In PowerShell, set the runtime environment variables (never commit real passwords to Git) and start Spring Boot on port **8080**:
```powershell
$env:SPRING_PROFILES_ACTIVE = "mysql"
$env:JWT_SECRET = "technova-local-mysql-demo-jwt-secret-key-at-least-64-characters-long"
$env:CORS_ALLOWED_ORIGINS = "http://localhost:5173"
$env:DEMO_SEED_ENABLED = "true"
$env:DEMO_ADMIN_PASSWORD = "<YOUR_LOCAL_DEMO_ADMIN_PASSWORD>"
$env:DEMO_MANAGER_PASSWORD = "<YOUR_LOCAL_DEMO_MANAGER_PASSWORD>"
$env:ULO_CONNECTORS_SIMULATED_MODE = "true"
Set-Location "C:\Users\Gokulraj A R\OneDrive\Desktop\User Lifecycle Orchestrator\backend"
.\mvnw.cmd spring-boot:run
```
Wait until you see `Started UloApplication` and `TechNova demo seed complete`.

## 4. Start the Frontend (Terminal 2)
Open a second PowerShell window and start Vite on port **5173**:
```powershell
Set-Location "C:\Users\Gokulraj A R\OneDrive\Desktop\User Lifecycle Orchestrator\frontend"
npm run dev
```
Open **http://localhost:5173/login** in your browser.

## 5. Demo Login Usernames
- **HR Admin:** `hr.admin@technova.example` (password = `$env:DEMO_ADMIN_PASSWORD`)
- **Manager:** `manager@technova.example` (password = `$env:DEMO_MANAGER_PASSWORD`)

## 6. Step-by-Step Manual Demonstration Script
1. **HR_ADMIN Login (`/login`):** Enter `hr.admin@technova.example` and your local admin password, then click **Sign in**. Explain that employees never get login accounts; only `HR_ADMIN` and `MANAGER` authenticate via JWT.
2. **Dashboard (`/dashboard`):** Point out the live database counts (employees, active policies, pending/draft counts) derived from MySQL.
3. **Employee Search & Profile (`/people`):** Search `Arun Kumar`, click his row to open the 520px profile drawer, and point out his department, role, manager (`Rohit Shah`), and lifecycle status.
4. **Fresh Employee Creation (`/people`):** Click **+ New employee**, enter a new fictional employee (e.g., `Meera Krishnan`, `meera.k@technova.example`, `Engineering`, `Software Engineer`, `Full-Time`, `Bengaluru`, manager `Rohit Shah`), click **Create employee**, reopen her drawer, and click **Trigger Joiner** (`Pending Approval`).
5. **Manager Login & Approval (`/approvals`):** Click **Sign out** in the sidebar, log in as `manager@technova.example`, open **Approvals**, open the pending request, click **Approve** -> **Confirm approval**. Refresh the browser to prove the `Approved` state persists in MySQL.
6. **Mover Workflow (`/people` & `/approvals`):** As `HR_ADMIN`, open `Divya S` (`TN-1002`), click **Edit**, update her role to `Team Lead`, and save. Show that her old role remains recorded in the audit log while her current profile updates.
7. **Leaver Workflow (`/people` & `/access`):** Open `Rahul Kumar` (`TN-1003`), click **Trigger Leaver** (`Auto-Revoking`), then open **Access & Expiry** -> **Provisioning queue** to show the `GITHUB REMOVE_FROM_TEAM` task. Explain honestly that external connectors (GitHub, Discord, Slack, Email) are marked `UNCONFIGURED` / `DEAD` when provider API tokens are not supplied, so ULO never fakes external SaaS revocation.
8. **Audit Log & Hash-Chain Verification (`/audit`):** Open **Audit Log** as `HR_ADMIN`, show the green **Chain verified** banner, click an entry row to inspect its redacted canonical JSON payload and SHA-256 hashes, and explain that `MANAGER` accounts are blocked from viewing this ledger.


## 6. Scheduled Lifecycle Request Generator (`ulo.request-generator`)
- **Purpose:** Generates at most **one** realistic lifecycle request per configured time window (default `PT1H`) at a randomized delay (`PT50M`) within the window, using `ApprovalService.triggerLifecycle(...)` so policy evaluation, approvals, notifications, and SHA-256 audit logs run identically to UI actions.
- **Configuration (`application.yml` / `application-mysql.yml`):**
  - `ulo.request-generator.enabled` (`false` by default in `application.yml`; `true` in `application-mysql.yml`, override via `ULO_REQUEST_GENERATOR_ENABLED=false` to disable immediately without code changes)
  - `ulo.request-generator.interval` (`PT1H`)
  - `ulo.request-generator.random-delay` (`PT50M`)
  - `ulo.request-generator.max-per-window` (`1`)
  - `ulo.request-generator.allowed-triggers` (`JOINER,MOVER,LEAVER`)
  - `ulo.request-generator.time-zone` (`UTC`)
- **Accelerated Local Verification Mode:** Override `ULO_REQUEST_GENERATOR_INTERVAL=PT30S`, `ULO_REQUEST_GENERATOR_RANDOM_DELAY=PT5S`, `ULO_REQUEST_GENERATOR_POLL_MS=5000` when starting the backend to verify window planning, execution, notifications, and restart idempotency within ~30 seconds without modifying production defaults.
- **Connector Boundaries:** External integrations remain unconfigured/simulated unless real provider credentials are supplied; no fake external provisioning/revocation success is claimed.


## 7. Operational Guide — Access Requests, 48h Expiry, Suspension & Login Suggestions
- **Random Access Requests:** With `ULO_REQUEST_GENERATOR_ENABLED=true`, 4–5 requests are planned per hourly window (`PT1H`, `PT55M` spread) at varying random timestamps and executed through `ApprovalService`. Disable anytime via `ULO_REQUEST_GENERATOR_ENABLED=false`.
- **Approving / Rejecting Requests:** Open `/approvals` as `HR_ADMIN` (org-wide) or `MANAGER` (direct reports only), inspect the requested resource and 48-hour expiry deadline, then click **Approve** or **Reject** (rejection preserves the record as `REJECTED` with reason).
- **Suspending a Suspicious User:** As `HR_ADMIN` on `/people`, open the employee drawer -> **Account Security** -> **Suspend Account**, enter a mandatory reason, and confirm. Existing JWTs fail immediately (`401`), new logins fail (`403`), pending tasks are cancelled, and active grants are queued for verified revocation. **Reactivate Account** restores authentication only (not previously revoked grants).
- **Testing Login Username Suggestions:** Open `http://localhost:5173/login` in Chrome; both fields start blank. Click **Work email** to view browser-saved username suggestions without pre-populating the password.


## 8. UX & Access-Removal Behavior
- **Login Landing:** `HR_ADMIN` and `MANAGER` always land on `/dashboard` after login; open `/approvals`, `/access`, or `/people` manually from the sidebar.
- **Notifications:** Opening the header bell automatically marks only the currently displayed notifications as read (`PATCH /api/v1/notifications/read-batch`); newly arriving notifications remain unread until viewed.
- **Expired Requests & Remove Access (`/access`):** Use **Expired requests** to inspect 48-hour expired requests (never active grants). Clicking **Remove Access** opens a confirmation drawer; on confirm, processing is attempted immediately after commit and polled every 10s by `ProvisioningWorkerJob` while the UI auto-refreshes every 3s until terminal completion.

## 5. Automation-First HR Event Ingestion & Reconciliation
- **Environment Variable:** Set `ULO_HR_WEBHOOK_SECRET` (never commit secrets) when testing signed HR webhook ingestion (`POST /api/v1/integrations/hr/events` with `X-ULO-Timestamp` and `X-ULO-Signature: sha256=<hmac>`).
- **Automatic Triggers:**
  - `POST /api/v1/integrations/hr/events`: Verifies constant-time `HmacSHA256` over `<timestamp>.<rawBody>`, enforces `ulo.hr-events.replay-window-seconds` (`300s`), deduplicates by `event_id` (`hr_events`), quarantines unknown/incomplete payloads, and dispatches `JOINER` / `MOVER` (desired-state diff) / `LEAVER` (approval-free grant enumeration) without requiring any logged-in user.
  - `ExitDateLifecycleJob`: Scans `employees.expiry_date <= today` in `ulo.hr-events.business-zone` and triggers idempotent `LEAVER` plans (`exit-date:{id}:{date}`).
- **Background Worker & Reconciliation:** `ProvisioningWorkerJob` recovers expired `RUNNING` leases (`recoverExpiredLeases`), runs verify-before-retry (`ConnectorExecutor.verify`), and `ReconciliationJob` / `POST /api/v1/residue/reconcile` (`HR_ADMIN`) records `reconciliation_runs` alongside `ResidueService` findings.
- **Notifications:** Opening the header bell (`CLOSED -> OPEN`) calls `PATCH /api/v1/notifications/read-all`, persists read state in MySQL, and hides the unread badge only after backend confirmation.

## 6. Optional Live Discord & GitHub Test Setup (Dedicated Sandbox Only)
- **Discord Test Server & Bot (`DISCORD_BOT_TOKEN`, `DISCORD_GUILD_ID`, `ULO_DISCORD_JDA_ENABLED=true`):**
  1. Create a **dedicated test Discord server** (never use a production/community server). Enable Developer Mode in Discord User Settings → Advanced to copy your **Guild (Server) ID** and test **Role ID**.
  2. In the [Discord Developer Portal](https://discord.com/developers/applications), create an application → **Bot** → enable **Server Members Intent** (`GUILD_MEMBERS`) → copy the Bot Token into a local ignored `.env` or PowerShell `$env:DISCORD_BOT_TOKEN`.
  3. Invite the bot to your test server with **Manage Roles** and **Kick Members** permissions, and drag the bot's role **above** the test role you want ULO to assign/remove.
  4. Set `employees.discord_id` on a fictional test employee to a test Discord user ID, and set `ULO_CONNECTORS_SIMULATED_MODE=false`.
- **GitHub Test Org & Team (`GITHUB_TOKEN`, `GITHUB_ORG`):**
  1. Create a **dedicated test GitHub organization** and test team (never use a production org).
  2. Generate a fine-grained/classic PAT with `admin:org` (or team membership read/write) scope and export `$env:GITHUB_TOKEN` and `$env:GITHUB_ORG` locally (never commit tokens).

## 7. Troubleshooting Direct `mvnw spring-boot:run` (`app.jwt.secret must not be blank`)
- `application.yml` defaults `spring.profiles.active` to `mysql` and reads `app.jwt.secret` from `${JWT_SECRET:}` (or an ignored local `.env` file).
- If you run `.\mvnw.cmd spring-boot:run` directly without `.\START_ULO.ps1`, set a >= 32-byte `$env:JWT_SECRET` in PowerShell (or in your local `.env`, never committed) first, or use `.\START_ULO.ps1` which populates local runtime env vars automatically.
