# Orchestrator — Email, Gmail SMTP, and Password Recovery Setup Guide

**Application:** Orchestrator — User Lifecycle Console (TechNova)  
**Scope:** Real Gmail SMTP, Local Mailpit Testing, Password Recovery OTP, Email Notifications, Global Search, and Logout/Session Security

---

## 1. Three Demo Mailboxes & Routing

| Role / Purpose | Database Table | Mailbox Address | Receives |
|---|---|---|---|
| `HR_ADMIN` | `users` (`id=1`) | `orchestrator.hr.demo@gmail.com` | HR_ADMIN password recovery OTPs, approval approved/rejected alerts, provisioning alerts |
| `MANAGER` | `users` (`id=2`) | `orchestrator.manager.demo@gmail.com` | MANAGER password recovery OTPs, pending approval assignment emails & in-app alerts |
| `EMPLOYEE` | `employees` (`TN-DEMO-01`) | `orchestrator.employee.demo@gmail.com` | Employee lifecycle notifications (Joiner, Mover, Leaver, Email connector events) |

> **Architectural Rule:** Employees are lifecycle-managed records, **not** console login users. Only `HR_ADMIN` and `MANAGER` authenticate into the Orchestrator console. Employee email addresses receive lifecycle notifications only and cannot request console password-recovery OTPs.

All recipient addresses are resolved dynamically from the MySQL `users` and `employees` tables (configured via forward-only Flyway migration `V17__configure_demo_mailboxes.sql`). Never hardcode recipient addresses in React components or Java services.

---

## 2. Sender Gmail vs. Recipient Gmail

- **Sender Mailbox (`MAIL_USERNAME` / `MAIL_FROM`):** The single Gmail account whose SMTP credentials authenticate with `smtp.gmail.com:587` to dispatch outbound messages.
- **Recipient Mailboxes:** The three database-stored addresses above (`orchestrator.hr.demo@gmail.com`, `orchestrator.manager.demo@gmail.com`, `orchestrator.employee.demo@gmail.com`).
- A single configured sender Gmail account can deliver to all three recipient mailboxes, subject to Google's account security settings and daily sending limits.

---

## 3. Gmail App Password Configuration

1. Sign in to the Google Account you will use as the **sender** (`MAIL_USERNAME`).
2. Enable **2-Step Verification** in Google Account → Security.
3. Open **App passwords** (`https://myaccount.google.com/apppasswords`), create an app password named `Orchestrator Local`, and copy the 16-character password.
4. **Security warning:** Never commit `.env` or paste a Gmail App Password into source code, frontend files, screenshots, or Git history.

---

## 4. Required Environment Variables

See `.env.example` at the repository root.

### Gmail SMTP Mode (`MAIL_MODE=smtp`)
```env
MAIL_MODE=smtp
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=your-sender@gmail.com
MAIL_PASSWORD=your-16-char-gmail-app-password
MAIL_FROM=your-sender@gmail.com
MAIL_SMTP_AUTH=true
MAIL_SMTP_STARTTLS=true
```

### Local Mailpit Mode (`MAIL_MODE=mailpit`)
```env
MAIL_MODE=mailpit
MAIL_HOST=localhost
MAIL_PORT=1025
MAIL_USERNAME=
MAIL_PASSWORD=
MAIL_FROM=orchestrator@technova.local
MAIL_SMTP_AUTH=false
MAIL_SMTP_STARTTLS=false
```

### Explicit Unconfigured State (`MAIL_MODE=unconfigured`)
- When `MAIL_MODE` is omitted or set to `unconfigured`, password recovery returns **HTTP 503 Service Unavailable** without leaking account existence and without pretending an email was sent.
- Orchestrator **never** falls back silently from `smtp` to `mailpit` or a mock sender.

---

## 5. Secure `.env` Setup

1. Copy `.env.example` to `.env` (`.env` is gitignored).
2. Populate `JWT_SECRET`, `DB_*`, and either `MAIL_MODE=smtp` (with real Gmail App Password) or `MAIL_MODE=mailpit`.
3. Never expose `MAIL_*` variables in `frontend/.env` or `VITE_*` variables.

---

## 6. Mailpit Local Testing

`docker-compose.yml` includes an optional `dev` profile service for Mailpit:

```powershell
docker compose --profile dev up -d mailpit
```

- **SMTP ingestion:** `localhost:1025`
- **Web inbox UI:** `http://localhost:8025`
- Mailpit is a local email catcher for development verification only — it is **not** external Gmail delivery.

---

## 7. HR_ADMIN & MANAGER Password Recovery Flow

1. **Request OTP (`POST /api/v1/auth/forgot-password`):**
   - Validates `MAIL_MODE` configuration (`503` if unconfigured).
   - Rate-limits by IP and normalized email.
   - Generates a cryptographically secure 6-digit OTP (`SecureRandom`), stores `SHA-256(otp + ":" + userId)`, expires in 10 minutes, and sends via `JavaMailSender`.
   - Always returns generic HTTP 200: `"If an account exists for this email address, a recovery code will be sent shortly."` (or `503` if SMTP delivery fails).
2. **Resend OTP (`POST /api/v1/auth/resend-reset-otp`):**
   - Enforces a 60-second resend cooldown, invalidates the previous OTP, and issues a fresh 6-digit OTP.
3. **Verify OTP (`POST /api/v1/auth/verify-reset-otp`):**
   - Uses pessimistic DB locking (`SELECT ... FOR UPDATE`), constant-time hash comparison, max 5 attempts, and single-use enforcement.
   - Issues a single-use `resetToken` (only its `SHA-256` hash is stored server-side).
4. **Reset Password (`POST /api/v1/auth/reset-password`):**
   - Validates `resetToken` expiry and single-use state, enforces password policy, updates `users.password_hash` via BCrypt, invalidates all outstanding recovery requests, writes an audit event, and requires manual sign-in.

---

## 8. Employee Lifecycle Email & Notification Routing

- **Approval Requested (`ApprovalService`):** Creates an in-app notification for the assigned manager and sends an email to `employee.getManager().getEmail()`.
- **Approval Approved / Rejected (`ApprovalService`):** Creates an in-app notification for active `HR_ADMIN` users and emails their stored addresses.
- **Provisioning / Email Connector (`EmailConnector`, `ProvisioningService`):** Dispatches lifecycle emails to `employee.getEmail()`. If SMTP fails during a lifecycle event, the in-app notification is preserved and never rolled back.

---

## 9. Search & Logout/Session Behaviour

- **Global Search (`GET /api/v1/search?q=...`):** Searches People (name, email, employee code, department, job role, lifecycle status), Approvals, Policies (`HR_ADMIN` only), and Provisioning Tasks with strict RBAC isolation.
- **Logout (`POST /api/v1/auth/logout`):** Prompts via `ConfirmDialog`, revokes the JWT `jti` server-side in `TokenRevocationService` (single-instance in-memory store), clears `sessionStorage` and React Query cache, and redirects to `/login` (`replace: true`).

---

## 10. Common SMTP Errors & Troubleshooting

| Symptom | Cause | Resolution |
|---|---|---|
| `503 Email delivery is not configured` | `MAIL_MODE=unconfigured` or missing `MAIL_USERNAME`/`MAIL_PASSWORD` | Set `MAIL_MODE=smtp` with Gmail App Password or `MAIL_MODE=mailpit` |
| `535-5.7.8 Username and Password not accepted` | Normal Gmail password used instead of App Password, or 2FA disabled | Generate a 16-char Gmail App Password with 2-Step Verification enabled |
| Connection timeout on port `587` | Firewall/ISP blocking outbound port 587 STARTTLS | Verify outbound `smtp.gmail.com:587` connectivity |

---

## 11. Verification Status Summary

- **Verified:** Database mailbox migration (`V17`), H2/Spring Boot integration tests (`63/63` including in-process SMTP OTP delivery and `503` unconfigured check), frontend Vitest (`59/59`), `ui-audit.mjs` (`72/72`), `ui-artifact-audit.mjs`, and live Playwright browser journeys.
- **Blocked by External Configuration (unless owner supplies `.env` Gmail App Password):** Live delivery to external Gmail servers (`smtp.gmail.com:587`) and checking the external Gmail web inboxes (`orchestrator.hr.demo@gmail.com`, `orchestrator.manager.demo@gmail.com`, `orchestrator.employee.demo@gmail.com`) require the project owner's Gmail App Password at runtime.
