# ULO — Design Reference Mapping (39 Inspected References)

**Directory:** `orchestrator-ui-design-images/`  
**Total Inspected Files:** `39 / 39` PNG images (all verified readable and intact)

## 1. Visual Design System Summary (from `33-ui-kit.png`, `38-logo-lockup.png`, `39-app-icon.png`)
- **Brand Identity:** **Orchestrator** — *User lifecycle console*, using the Electron Orbit emblem (deep teal `#134E4A` rounded square, white orbital ring + electron dot, live teal `#14B8A6` core).
- **Palette:** Canvas `#F6F7F8`, Surface `#FFFFFF`, Sunken `#EDEFF1`, Border `#DFE3E6`, Strong Border `#C4CAD0`, Deep Teal `#134E4A`, Primary Teal `#0F766E`, Hover Teal `#115E59`, Soft Teal `#CCFBF1`, Live Teal `#14B8A6`, Code Background `#1C2B29`, Primary Text `#1B1F23`, Secondary Text `#4A5259`, Muted Text `#6B737A`.
- **Typography Scale:** Page title `32px` bold, Section/Card title `18px` bold, Body `15–16px` regular, Meta/supporting `13–14px` regular, `JetBrains Mono` for hashes/JSON/IDs.

---

## 2. Complete Reference-to-Route Mapping

| # | Reference Filename | Dimensions | Target Route / Component | Notes & Key Elements |
|---|---|---|---|---|
| 01 | `01-landing-page.png` | 2880×6620 | `/` (`LandingPage`) | Utility bar, env banner, hero (`Access follows the employee...`) + orbit diagram, Joiner/Mover/Leaver cards, 6 capability cards, audit trace preview, 4 integrations, CTA band, footer |
| 02 | `02-login.png` | 2880×1800 | `/login` (`LoginPage`) | Full-viewport 2-column split: full-height left brand panel with orbit diagram + bottom audit note; right centered Sign-in card with email/password/eye toggle/Remember my email |
| 03 | `03-login-invalid-credentials.png` | 2880×1800 | `/login` (401 error state) | Red inline alert banner (`Invalid credentials`) + red error input border |
| 04 | `04-login-rate-limited.png` | 2880×1800 | `/login` (429 error state) | Amber countdown banner (`Too many sign-in attempts — Wait 58 seconds`) + disabled countdown submit button |
| 05 | `05-login-server-unreachable.png` | 2880×1800 | `/login` (network error state) | Red server-unreachable banner (`Cannot reach the server — Check that the backend is running`) |
| 06 | `06-dashboard.png` | 2880×3280 | `/dashboard` (`DashboardPage`) | 4 KPI cards, Lifecycle activity chart, Approvals waiting, Lifecycle feed, Needs attention, Expiring soon, Connector health |
| 07 | `07-people-directory.png` | 2880×2880 | `/people` (`PeoplePage`) | Header + Export CSV / `+ New employee`, search + dropdown filters + status filter chips, table with state pills, access icons, expiry, pagination |
| 08 | `08-employee-drawer-overview.png` | 2880×2200 | `/people` (Drawer: Overview) | 520px+ slide-over drawer with profile grid, lifecycle timeline, bottom `Change role` and `Offboard` actions |
| 09 | `09-employee-drawer-access-diff.png` | 2880×2200 | `/people` (Drawer: Access) | Role-change diff (`Added`, `Removed`, `Retained`), pending approval callout, current access grants table, verified audit footer |
| 10 | `10-employee-drawer-execution-log.png` | 2880×2200 | `/people` (Drawer: Execution log) | Provisioning task execution rows, dark `#1C2B29` redacted JSON payload block, `Retry now` button, grant status list |
| 11 | `11-employee-drawer-audit.png` | 2880×2200 | `/people` (Drawer: Audit) | Per-employee reverse-chronological hash-chained audit entries |
| 12 | `12-add-employee.png` | 2880×3000 | `/people/new` / Add Employee | Two-column form: Employee details + Access preview (`Dry-run` matched policies/grants) |
| 13 | `13-offboard-confirm.png` | 2880×1800 | Offboard Confirmation Modal | Impact checklist, `Revoke now` vs grace period radio cards, destructive red CTA |
| 14 | `14-role-change-preview.png` | 2880×1800 | Role Change (Mover) Modal | Current vs New role selector, `Added` / `Removed` / `Retained` preview cards, manager approval callout |
| 15 | `15-approvals-inbox.png` | 2880×2600 | `/approvals` (`ApprovalsPage`) | Pending/Decided/Expired tabs, approval cards with `Approve`/`Reject`/`View details`, right-hand Request details panel |
| 16 | `16-public-approval-page.png` | 2880×2360 | `/public/approve` (`PublicApprovalPage`) | Standalone header, employee card, requested access table, reason banner, optional comment, Approve/Reject |
| 17 | `17-public-approval-recorded.png` | 2880×1800 | `/public/approve` (Completed) | Single-use confirmation card with decision, actor, timestamp, audit reference |
| 18 | `18-public-approval-mobile.png` | 780×3000 | `/public/approve` (Mobile 390px) | Single-column stacked cards and full-width Approve/Reject buttons |
| 19 | `19-access-and-expiry.png` | 2880×2500 | `/access` (`AccessPage`) | 4 KPI cards, Expiry timeline with `Today` marker, Upcoming revocations table & due task execution |
| 20 | `20-workflows-list.png` | 2880×2120 | `/workflows` (`WorkflowsPage`) | Filter chips (`All`, `Joiner`, `Mover`, `Leaver`), workflow/run status table |
| 21 | `21-workflow-builder.png` | 2880×2240 | `/workflows/:id` (if applicable) | Visual node canvas + right inspector + Policy JSON (Note: only expose real backend capabilities; do not fake builder persistence) |
| 22 | `22-blast-radius-simulation.png` | 2880×2000 | Policy Simulation Modal | Dry-run KPI summary (`People affected`, `Resources granted`, `Privileged actions`, `Conflicts`) + warnings |
| 23 | `23-policies-list.png` | 2880×2360 | `/policies` (`PoliciesPage`) | Trigger filter chips, rules table with trigger pill, conditions, app icons, priority, approval flag, active toggle |
| 24 | `24-policy-detail.png` | 2880×2520 | `/policies/:id` (Detail view) | Summary card, Conditions (`All AND`), Actions list, Policy JSON (`#1C2B29`), Version/Simulation cards |
| 25 | `25-audit-log-verified.png` | 2880×3000 | `/audit` (`AuditPage` - Verified) | Green `Chain verified` banner (`Verify again`), search/filter controls, audit table, canonical redacted JSON payload + hash pair |
| 26 | `26-audit-chain-broken.png` | 2880×2520 | `/audit` (Broken chain state) | Red `Chain broken at entry ...` alert, highlighted broken row, stored vs recomputed hash comparison |
| 27 | `27-residue-findings.png` | 2880×2520 | `/residue` (`ResiduePage`) | 4 KPI cards, `Run scan` CTA, scope disclaimer banner, findings table with `Resolve` |
| 28 | `28-integrations.png` | 2880×2840 | `/integrations` (`IntegrationsPage`) | 2×2 connector cards (`GitHub`, `Discord`, `Email`, `Slack`) with honest `SIMULATED` / `UNCONFIGURED` / `Healthy` status & `Test connection` |
| 29 | `29-reports.png` | 2880×2520 | `/reports` (`ReportsPage`) | Compliance report export controls + live summary preview + calculation notes |
| 30 | `30-command-palette.png` | 2880×1800 | Global `Cmd/Ctrl+K` Palette | Quick navigation / people search modal (only expose real actions) |
| 31 | `31-copilot-chat.png` | 2880×1800 | Copilot Panel (Reference only) | Not an implemented AI backend feature — do not invent fake AI backend |
| 32 | `32-settings.png` | 2880×3000 | `/settings` (or Managers management) | Managers list / `+ Add manager` (only expose real supported backend settings) |
| 33 | `33-ui-kit.png` | 2880×3000 | Design System Token Reference | Exact colour swatches, status pills, buttons, form fields, toasts, type scale, stat cards, empty state |
| 34 | `34-email-approval-request.png` | 2880×2000 | Email Template Reference | Approval request email layout |
| 35 | `35-email-employee-invitation.png` | 2880×2000 | Email Template Reference | Onboarding invitation email layout |
| 36 | `36-dashboard-tablet.png` | 1668×3400 | `/dashboard` (Tablet 768–834px) | Collapsible drawer navigation + responsive 2-column KPI grid + stacked panels |
| 37 | `37-login-mobile.png` | 780×2200 | `/login` (Mobile 390px) | Single-column top brand header + full-width Sign-in card |
| 38 | `38-logo-lockup.png` | 2400×1040 | Brand Lockup | Official `Orchestrator — User lifecycle console` lockup + palette swatches |
| 39 | `39-app-icon.png` | 512×512 | App Icon / Favicon | Official 512×512 Electron Orbit icon (`#134E4A` + `#14B8A6`) |
