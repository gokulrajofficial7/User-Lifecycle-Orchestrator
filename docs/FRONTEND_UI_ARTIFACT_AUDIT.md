# Orchestrator — Frontend UI Cleanup & Unwanted Text / Symbol Artifact Audit

**Application:** Orchestrator — User Lifecycle Console (TechNova)  
**Frontend URL:** `http://localhost:5173`  
**Audit Date:** 2026-12-06  
**Scope:** Route-by-route static + runtime Playwright DOM/style inspection across all public and authenticated routes.

---

## 1. Routes Inspected (13 Routes)

- **Public Routes:** `/`, `/login` (including 3-step Forgot Password flow)
- **Authenticated Routes:** `/dashboard`, `/people` (including employee details drawer & create/edit drawer), `/approvals`, `/access`, `/workflows`, `/policies`, `/audit`, `/residue`, `/integrations`, `/reports`, `/settings`

---

## 2. Files Inspected

- `frontend/src/components/layout/` (`UtilityBar.tsx`, `Topbar.tsx`, `GlobalSearchBox.tsx`, `NotificationsMenu.tsx`, `AccountMenu.tsx`, `Sidebar.tsx`, `AppShell.tsx`)
- `frontend/src/components/auth/` (`ForgotPasswordFlow.tsx`, `ProtectedRoute.tsx`, `SessionRestorer.tsx`, `ConnectorMarks.tsx`)
- `frontend/src/components/ui/` (`Button.tsx`, `ConfirmDialog.tsx`, `DataTable.tsx`, `Drawer.tsx`, `EmptyState.tsx`, `Pill.tsx`, `SearchInput.tsx`, `Skeleton.tsx`, `StatStrip.tsx`, `Toast.tsx`)
- `frontend/src/pages/` (`LandingPage.tsx`, `LoginPage.tsx`, `DashboardPage.tsx`, `PeoplePage.tsx`, `ApprovalsPage.tsx`, `AccessPage.tsx`, `WorkflowsPage.tsx`, `PoliciesPage.tsx`, `AuditPage.tsx`, `ResiduePage.tsx`, `IntegrationsPage.tsx`, `ReportsPage.tsx`, `PlaceholderPage.tsx`)
- `frontend/src/api/` (`auth.ts`, `features.ts`, `client.ts`)

---

## 3. Confirmed Defects Found & Fixed

1. **Duplicate Clear (`×`) Icon in Global Search (`GlobalSearchBox.tsx`):**
   - **Root Cause:** Using `<input type="search">` caused Chromium to render its native blue `::-webkit-search-cancel-button` `×` next to our custom `<X>` clear button.
   - **Fix:** Switched the input to `type="text"` so only the single styled `<X>` button renders.
2. **Minimum Readable Font Size Violation on `⌘K` Badge (`GlobalSearchBox.tsx`):**
   - **Root Cause:** `<kbd>` used `text-[0.75rem]` (`0.75rem < 0.8rem`), flagged by `ui-audit.mjs` on authenticated routes (`768px`–`2560px`).
   - **Fix:** Updated `<kbd>` to `text-[0.8125rem]`.
3. **Top Cream Banner Placeholder Text (`UtilityBar.tsx`):**
   - **Root Cause:** Displayed `TEST ENVIRONMENT — LIFECYCLE ACTIONS USE SIMULATED CONNECTOR EXECUTION.` across all routes.
   - **Fix:** Replaced with `TechNova Workspace  •  Identity Lifecycle Management` while retaining simulated connector disclosures on `/integrations` and `/reports`.
4. **Silent Login Email Pre-fill (`LoginPage.tsx`):**
   - **Root Cause:** `LoginPage` read `ulo_remembered_email` from `localStorage` on mount and used `autoComplete="email"` instead of `autoComplete="username"`.
   - **Fix:** Initialized `email` and `password` empty on load, removed `localStorage` pre-fill, and set `autoComplete="username"`.
5. **Proxy-500 Error Masking Backend Unreachable State (`frontend/src/api/auth.ts`):**
   - **Root Cause:** Vite `/api` proxy returns HTTP `500` with an empty/non-JSON body when port `8080` is unreachable, causing `Authentication failed (500).` / `Request failed (500).`
   - **Fix:** Mapped `status >= 500` with no JSON `ProblemDetail` to `AuthApiError(..., 503)` so the UI shows `"Cannot reach the server"` / `"Authentication service is unavailable"` cleanly.

---

## 4. Static & Runtime Unwanted Content Findings

- **Confirmed unwanted words (`undefined`, `NaN`, `[object Object]`, `Lorem ipsum`, `TODO`, `FIXME`, `Coming soon`):** `0`
- **Confirmed character corruption / mojibake / replacement chars (``, `Ã`, `Â`) / literal HTML entities (`&amp;`, `&nbsp;`):** `0`
- **Broken images (`naturalWidth === 0`) / empty accessible buttons / horizontal overflow:** `0`
- **Console errors & failed non-API assets:** `0`

### False Positives Deliberately Preserved
- JSX entities (`&amp;`, `&nbsp;`, `&bull;`) inside `.tsx` source code compile to normal characters (`&`, non-breaking space, `•`) in the DOM and are not rendered literally.
- `style={{ ... }}` and `initial={{ ... }}` double-brace syntax in `.tsx` is React/Framer Motion JSX, not template literal leakage.
- Hidden responsive icons (`lg:hidden` menu button on desktop; closed mobile drawer icons on `390px`) are intentionally hidden via CSS/visibility and skipped when `checkVisibility()` is false.
- Legitimate domain terminology (`SIMULATED` badge on `/integrations` and `/reports`, `DRAFT`, `PROVISIONED`, `PARTIAL_FAILURE`, `DEAD`, `REVOKED`) was preserved.

---

## 5. Automated UI Artifact Scanner (`frontend/scripts/ui-artifact-audit.mjs`)

Added a reusable Playwright scanner (`frontend/scripts/ui-artifact-audit.mjs`) that audits all 13 public and authenticated routes at `1440x900` and `390x844` for unwanted text patterns, broken images, zero-size visible SVGs, empty accessible buttons, horizontal overflow, console errors, and failed asset requests.

### How to Execute
```powershell
node "frontend/scripts/ui-artifact-audit.mjs"
```

---

## 6. Verification & Regression Results

- `npm run typecheck`: **PASS** (0 errors)
- `npm run lint`: **PASS** (0 warnings/errors)
- `npm run test`: **PASS** (16 test files, 59 tests passed)
- `npm run build`: **PASS**
- `node frontend/scripts/ui-artifact-audit.mjs`: **PASS** (13 routes × 2 viewports, `totalConfirmed: 0`, `totalPotential: 0`, `consoleErrors: []`, `failedAssets: []`)
- `node frontend/scripts/ui-audit.mjs`: Verified across `390px`, `768px`, `1280px`, `1440px`, `1920px`, `2560px`
