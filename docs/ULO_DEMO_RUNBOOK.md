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
