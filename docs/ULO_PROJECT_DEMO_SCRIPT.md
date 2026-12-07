# ULO — Project Presentation & Demo Script (8–9 Minutes)

## 1. 30-Second Introduction
"Good morning. Our project is **User Lifecycle Orchestrator (ULO)** — branded as **Orchestrator** — an enterprise-style Identity and Access Management platform. Its goal is simple: *Every identity. Accounted for.* Whenever an employee joins, changes roles, or leaves an organization, ULO coordinates policy evaluation, manager approvals, provisioning queues, and a tamper-evident SHA-256 audit log backed by MySQL."

## 2. 2-Minute Architecture Explanation
"ULO is built as a clean modular monolith:
- **Frontend:** React 18, TypeScript, Vite, and Tailwind CSS with TanStack Query and Zustand.
- **Backend:** Java 21 and Spring Boot 3 with Spring Security, stateless JWT authentication, and BCrypt password hashing.
- **Database:** MySQL with 14 Flyway migrations (`V1`–`V14`) and JPA/Hibernate `ddl-auto: validate`.
- **Security Model:** Employees are lifecycle subjects stored in the `employees` table—they never log into ULO. Only `HR_ADMIN` and `MANAGER` operators authenticate, and managers are scoped strictly to their direct reports."

## 3. 3-Minute Live Feature Walkthrough
1. **Login & Dashboard:** "I'll sign in as `hr.admin@technova.example`. On the Dashboard, all counts—21 employees, 5 active policies, pending items—are computed directly from MySQL."
2. **People Directory:** "In **People**, I can search for `Arun Kumar`, open his profile drawer, and inspect his department, job title, manager (`Rohit Shah`), and lifecycle status. If I create a brand-new employee like `Surya Prakash` and click **Trigger Joiner**, ULO evaluates our active policies and puts him in `Pending Approval`."
3. **Approvals & Role Separation:** "Now I'll sign out and sign in as `manager@technova.example`. In **Approvals**, Rohit sees his team's requests and approves them. If Rohit tries to open **Audit Log**, the backend and UI restrict full ledger verification to `HR_ADMIN`."
4. **Access & Audit:** "Signing back in as `HR_ADMIN`, **Access & Expiry** shows active/revoked grants and the provisioning queue, and **Audit Log** shows the green **Chain verified** banner along with each entry's redacted JSON payload and SHA-256 hash chain."

## 4. 2-Minute Joiner / Mover / Leaver Explanation
- **Joiner:** "New hires start in `DRAFT`, policies determine required GitHub/Discord/Email access, and a manager approves before provisioning tasks are queued."
- **Mover:** "When `Divya S` moves from `Software Engineer` to `Team Lead`, her new role is saved while her original role remains preserved in the immutable audit log, and her `MOVER` approval dispatches updated team access."
- **Leaver:** "When `Rahul Kumar` is offboarded via **Trigger Leaver**, his status moves to `AUTO_REVOKING` and revocation tasks are queued—never leaving orphaned access behind."

## 5. 1-Minute Security & Database Explanation
"Every state change—logins, employee updates, approvals, and provisioning—is written to `audit_logs` using canonical JSON with secret redaction and chained SHA-256 hashes (`SHA-256(prevHash + payload + timestamp)`). Clicking **Verify again** recomputes the entire chain from the genesis row to prove zero tampering in MySQL."

## 6. Honest Limitations & Conclusion
"To keep the platform truthful, external SaaS connectors (GitHub, Discord, Slack, Email) are marked `UNCONFIGURED` when live API tokens aren't supplied, so unconfigured tasks accurately report `DEAD / UNCONFIGURED` rather than faking external success. Secondary placeholder views (`/workflows`, `/residue`, `/reports`) are also clearly labeled as awaiting dedicated endpoints. Thank you—I'm happy to take questions."
