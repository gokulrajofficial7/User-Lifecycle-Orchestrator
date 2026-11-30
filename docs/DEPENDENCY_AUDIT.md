# ULO Frontend Dependency Advisory Audit & Migration Plan

**Date**: 2026-11-30  
**Commands**: `npm audit`, `npm audit --omit=dev --json`  

---

## 1. Summary

- **Production Dependencies (`npm audit --omit=dev`)**: **3** advisories (`0` critical, `1` high, `2` moderate).
- **All Dependencies (`npm audit`)**: **15** advisories (`2` critical dev-only in `tinypool`, `2` high, `11` moderate).
- **Non-breaking patches**: `npm audit fix` confirmed **0** semver-compatible fixes exist; every advisory requires a **major breaking upgrade**.

---

## 2. Production Advisories (Exact Details)

| Package | Installed Range | Advisory IDs | Severity | Patched Version | Breaking? | ULO Exposure Assessment & Migration Plan |
|---|---|---|---|---|---|---|
| `zod` | `^3.23.0` (`<4.6.6`) | `GHSA-mrhx-c7xc-m3w5` (Source `1243066`: memory exhaustion on oversized constrained collections) | **High** | `4.6.7` | **Yes** (`isSemVerMajor: true`) | Used for client-side React Hook Form validation (`LoginPage`, `EmployeeFormDrawer`, `PolicyFormDrawer`). **Migration**: Upgrade `zod` to `^4.6.7` + verify `@hookform/resolvers` v3/v4 compatibility and re-run all 45 Vitest specs. |
| `react-router` / `react-router-dom` | `^6.28.0` (`6.0.0 - 7.17.0`) | `GHSA-wrjc-x8rr-h8h6` (Source `1124268`: open redirect via backslash in `<Link>`/`useNavigate`), `GHSA-337j-9hxr-rhxg` (Source `1124272`: SSR hydration `deserializeErrors()`) | **Moderate** | `7.18.7` | **Yes** (`isSemVerMajor: true`) | ULO is a client-side Vite SPA (no SSR hydration) and uses static internal route strings in `<Link>`/`navigate`. **Migration**: Upgrade `react-router-dom` to `^7.18.7`, remove v7 future flag warnings, and verify `ProtectedRoute` + all page tests. |

---

## 3. Development-Only Advisories (`12` total)

- `tinypool <=2.1.1` (via `vitest <=4.1.10`) — **Critical** (`GHSA-5gmw-xhrv-c9v3`, `GHSA-85c8-ppgw-ccpr`); patched in `vitest@5.1.2` (breaking).
- `@vitest/mocker <=4.1.11` (via `vitest`) — **Moderate** (`GHSA-82fw-gwwq-j7x9`, `GHSA-qxg6-89mg-rqv8`); patched in `vitest@5.1.2` (breaking).
- `esbuild <=0.24.2` / `vite <=6.4.3` — **Moderate** (`GHSA-67mh-4wv8-2f99`, dev server only); patched in `vite@8.4.0` (breaking).
- `minimatch 7.0.0–11.0.0` (via `@typescript-eslint/* 6.16.0–8.72.2`) — **Moderate** (`GHSA-g3hv-75wg-m249`, lint CLI only); patched in `@typescript-eslint/parser@8.74.0` (breaking).

**Policy**: None of the dev-only packages ship in `dist/`. Major upgrades will be evaluated via scheduled Dependabot PRs with full regression testing rather than forced without compatibility analysis.
