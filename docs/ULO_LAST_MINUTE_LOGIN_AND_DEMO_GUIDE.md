# ULO — Last-Minute Login & Live Demo Guide

**Product:** Orchestrator (User Lifecycle Orchestrator)  
**Tagline:** *Every identity. Accounted for.*  
**Frontend URL:** `http://localhost:5173`  
**Backend API URL:** `http://localhost:8080`  
**Database:** MySQL (`ulo_db` on `127.0.0.1:3306`)

---

## 1. Starting the Application

From the repository root (`User Lifecycle Orchestrator`), run:

```powershell
.\START_ULO.ps1
```

- `START_ULO.ps1` starts:
  - **Spring Boot Backend** on `http://localhost:8080` with `SPRING_PROFILES_ACTIVE=mysql`, `DEMO_SEED_ENABLED=true`, and `ULO_CONNECTORS_SIMULATED_MODE=true`.
  - **Vite React Frontend** on `http://localhost:5173`.
- If `DEMO_ADMIN_PASSWORD` and `DEMO_MANAGER_PASSWORD` are not already set in your PowerShell session, `START_ULO.ps1` prompts for them securely (`Read-Host -AsSecureString`). Do **not** commit plaintext passwords to any file in Git.
- To stop both servers cleanly after the demonstration, run:

```powershell
.\STOP_ULO.ps1
```

---

## 2. Verified Login Accounts (MySQL `ulo_db`)

Both accounts were verified against `ulo_db.users` and `POST /api/v1/auth/login`:

| Role | Display Name | Login Email | Purpose in Demo |
| :--- | :--- | :--- | :--- |
| `HR_ADMIN` | **Kavya Menon** | `hr.admin@technova.example` | Create employees, trigger Joiner / Mover / Leaver, view policies, workflows, integrations, reports, and audit log |
| `MANAGER` | **Rohit Shah** | `manager@technova.example` | Review pending access approvals on `/approvals`, approve or reject requests, run due provisioning tasks |

> **Security Note:** Passwords are stored as BCrypt hashes in `ulo_db.users` and configured locally via `DEMO_ADMIN_PASSWORD` / `DEMO_MANAGER_PASSWORD` environment variables.

---

## 3. Verified Demo Employees in `ulo_db`

Use these exact verified records during the live evaluation:

| Lifecycle Scenario | Employee Name | Code | Department / Role | Current Status | Why Use This Record |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **JOINER (Create Live)** | *Create live via `+ New employee`* | Auto-generated (`EMP-...`) | `Engineering` / `Software Engineer` | Starts as `DRAFT` | Matches active Engineering Joiner policies (`TechNova Engineering Joiner GitHub` + `Discord`) and creates a live Manager approval request |
| **JOINER (Existing Draft)** | **Aditya Joshi** | `TN-1015` | `Product` / `Product Manager` | `DRAFT` | Pre-seeded `DRAFT` record ready to inspect |
| **MOVER (Promotion)** | **Surya Prakash** | `EMP-0CAEC16823D4` | `Engineering` / `Software Engineer` | `PROVISIONED` | Has active `GITHUB: eng-core` and `DISCORD: engineering` grants; promoting / triggering `MOVER` demonstrates `TechNova Lead Promotion Access` (`GITHUB: eng-leads`) |
| **LEAVER (Offboarding)** | **Ananya R** | `TN-1010` | `Engineering` / `Team Lead` | `PROVISIONED` | Has active `GITHUB: eng-leads` grant ready for revocation during `LEAVER` |
| **LEAVER (Contractor)** | **Nikhil Rao** | `TN-1017` | `Engineering` / `Senior Software Engineer` (`CONTRACTOR`) | `PROVISIONED` | Demonstrates contractor offboarding policies (`TechNova Leaver GitHub Revocation` + `TechNova Contractor Expiry Notice`) |
| **Historical Failure Reference** | **Arun Kumar** | `TN-1001` | `Engineering` / `Software Engineer` | `PARTIAL_FAILURE` | Shows real failed (`DEAD` / `UNCONFIGURED`) tasks before simulated mode was enabled |
| **Already Revoked Reference** | **Deepak Sharma** | `TN-1019` | `Sales` / `Sales Executive` | `REVOKED` | Shows completed historical offboarding (`REVOKED` grant) |

---

## 4. Click-by-Click Live Demo Script (14 Steps)

### Part A — HR Admin: Login, Dashboard, & Joiner Initiation
1. Open `http://localhost:5173` and click **Sign in** (or navigate to `http://localhost:5173/login`).
2. Sign in as **HR Admin**:
   - **Work email:** `hr.admin@technova.example`
   - **Password:** *(enter your local `DEMO_ADMIN_PASSWORD`)*
   - **Expected:** Redirects to `/dashboard` showing **Kavya Menon (`HR admin`)** in the sidebar footer.
3. Review **Dashboard** (`/dashboard`):
   - **Expected:** Live KPI cards (total employees, pending approvals, active grants, task counts) and charts backed by MySQL.
4. Navigate to **People** (`/people`):
   - **Expected:** Realistic TechNova employee directory (`Arun Kumar`, `Divya S`, `Aditya Joshi`, `Ananya R`, `Nikhil Rao`, `Surya Prakash`, etc.).
5. Click **`+ New employee`** to create a live Joiner:
   - **Full Name:** e.g. `Meera Demo`
   - **Work Email:** `meera.demo@technova.example`
   - **Department:** `Engineering`
   - **Job Title:** `Software Engineer`
   - **Employment Type:** `FULL_TIME`
   - **Manager:** `Rohit Shah`
   - Click **Create** -> **Expected:** Appears in `/people` with `DRAFT` status.
6. Click the newly created employee row to open the **Employee Drawer**, then click **Trigger Joiner**:
   - **Expected:** Evaluates active `JOINER` policies (`eng-core` on GitHub, `engineering` on Discord) and creates a `PENDING` approval request.

### Part B — Manager: Approval & Simulated Provisioning
7. Click the **Sign out** icon next to **Kavya Menon** in the bottom-left sidebar.
8. Sign in as **Manager**:
   - **Work email:** `manager@technova.example`
   - **Password:** *(enter your local `DEMO_MANAGER_PASSWORD`)*
9. Navigate to **Approvals** (`/approvals`):
   - **Expected:** Shows the `PENDING` Joiner request for your new Engineering employee.
   - Click **Approve** (optionally add a comment such as `"Approved for Engineering onboarding"`).
   - **Expected:** Request changes to `APPROVED`, employee moves to `PROVISIONING`, and provisioning tasks are queued.
10. Navigate to **Access & Expiry** (`/access`) and click **Run due tasks**:
    - **Expected:** Queued `GITHUB` (`ADD_TO_TEAM`) and `DISCORD` (`ASSIGN_ROLE`) tasks execute in `SIMULATED` mode and transition to `DONE`.
    - Open the employee in `/people` -> **Expected:** Status is now `PROVISIONED` with `ACTIVE` access grants.

### Part C — HR Admin: Mover, Leaver, Workflows, Integrations, Reports & Audit
11. Sign out of **Rohit Shah** and sign back in as **Kavya Menon** (`hr.admin@technova.example`).
12. **Mover Demo:** On `/people`, open **Surya Prakash** (`EMP-0CAEC16823D4`), trigger **Mover** (or update job title to `Team Lead` and trigger **Mover**):
    - **Expected:** Evaluates `TechNova Lead Promotion Access` (`GITHUB: eng-leads`).
13. **Leaver Demo:** On `/people`, open **Ananya R** (`TN-1010`) or **Nikhil Rao** (`TN-1017`) and trigger **Leaver**:
    - **Expected:** Initiates offboarding revocation tasks (`REMOVE_FROM_TEAM` / `SEND_EMAIL`); running due tasks on `/access` completes revocation cleanly.
14. **Governance & Operations Walkthrough:**
    - **Workflows (`/workflows`):** Shows live Joiner/Mover/Leaver workflow runs and task completion counts (`doneTasks / totalTasks`).
    - **Integrations (`/integrations`):** Shows `GITHUB`, `DISCORD`, `EMAIL`, and `SLACK` honestly reporting `SIMULATED` execution mode (`UNCONFIGURED` health status when no external tokens are supplied) — never falsely claiming live external SaaS connections.
    - **Reports (`/reports`):** Shows live summary counts (`totalEmployees`, `employeesByStatus`, `approvalsByStatus`, `grantsByStatus`, `tasksByStatus`, `connectorsSimulated`).
    - **Audit Log (`/audit`):** Click **Verify again** -> **Expected:** Green **`Chain verified`** banner confirming zero broken hash-chain links across all entries.
    - **Persistence Check:** Press `F5` (reload page) on `/people` and `/audit` -> **Expected:** All newly created employees, approvals, grants, and audit events reload from MySQL `ulo_db`.

---

## 5. Evaluator Talking Points

- **Tamper-Evident Audit Chain:** Every state transition (`AUTH_LOGIN_SUCCESS`, `EMPLOYEE_CREATED`, `JOINER` / `MOVER` / `LEAVER`, `APPROVAL_DECIDED`, `PROVISIONING_TASK_DONE`) is SHA-256 hash-chained (`previous_hash` -> `entry_hash`) and verifiable on `/audit` via `GET /api/v1/audit/verify`.
- **Separation of Duties (RBAC):** `HR_ADMIN` initiates lifecycle changes; `MANAGER` approves access requests (`@PreAuthorize` + service-level checks).
- **Truthful Connector Architecture:** `ConnectorRouter` supports both real external connectors (when tokens are configured) and deterministic `SIMULATED` mode (`ULO_CONNECTORS_SIMULATED_MODE=true`) for safe offline/academic evaluation, clearly surfaced in `/integrations` and `/reports`.
- **Resilient Task Queue:** Failed external calls are recorded as `DEAD` with explicit error codes (`UNCONFIGURED`, as seen on `TN-1001` `Arun Kumar`) rather than silently succeeding.

---

## 6. Quick Troubleshooting & Recovery

- **Backend won't start / Port `8080` or `5173` busy:**
  Run `.\STOP_ULO.ps1`, verify no leftover Java/Node process is holding ports `8080` or `5173`, then re-run `.\START_ULO.ps1`.
- **Login fails with 401:**
  Verify `DEMO_SEED_ENABLED=true` and that `DEMO_ADMIN_PASSWORD` / `DEMO_MANAGER_PASSWORD` match the values used when starting `START_ULO.ps1`.
- **Provisioning tasks fail instead of completing:**
  Confirm `ULO_CONNECTORS_SIMULATED_MODE=true` is set (handled automatically by `START_ULO.ps1`).
- **MySQL connection error:**
  Ensure the Windows MySQL service (`MySQL97` or `MySQL`) is running on `127.0.0.1:3306` and `ulo_db` is accessible for `ulo_user`.
