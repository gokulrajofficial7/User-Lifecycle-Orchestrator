# Frontend Day 1 Progress

## Module 0 — Frontend Scaffold (`feature/day1-frontend-scaffold`)
- **Status**: Complete
- **Stack**: Vite 5, React 18.3, TypeScript (strict), Tailwind CSS 3.4, React Router 6, TanStack Query 5, Zustand 5, React Hook Form + Zod, Lucide React, Framer Motion 11, `@xyflow/react` 12, ESLint, Prettier, Vitest + React Testing Library + MSW.
- **Fonts**: Self-hosted `@fontsource/geist-sans`, `@fontsource/instrument-serif`, `@fontsource-variable/jetbrains-mono` (no external CDN/Google Fonts).
- **Config**: `@/*` path alias, `.env.example` (`VITE_API_BASE_URL=http://localhost:8080`), scripts (`dev`, `build`, `lint`, `format`, `typecheck`, `test`).
- **Verification**: `npm run test` (2/2), `npm run typecheck`, `npm run lint`, `npm run format`, `npm run build` all passing.

## Module 4 — Design System (`feature/day1-design-system`)
- **Status**: Complete
- **Tokens**: Core colors (`#0F172A`, `#FFFFFF`, `#F8FAFC`, `#E2E8F0`, `#CBD5E1`, `#64748B`), all 6 semantic status pill color sets, shadows (`xs`, `sm`, `md`, `float`), radii (`6px`, `10px`, `16px`), dimension tokens (`232px` sidebar, `520px` drawer, `280px` node, `320px` inspector), spring presets `(400, 30)` and `(260, 26)`, `.glass`, `.dot-grid`, `.dot-grid-masked`, and `prefers-reduced-motion`.
- **Components (11)**: `Button`, `Pill`, `StatStrip`, `DataTable`, `Drawer`, `Node`, `ToastContainer`/`useToastStore`, `EmptyState`, `Skeleton`/`SkeletonText`, `SearchInput`, `ConfirmDialog`.
- **Showcase**: Dev-only route `/dev/design-system` guarded by `import.meta.env.DEV`.
- **Verification**: `npm run test` (16/16), `npm run typecheck`, `npm run lint` (0 warnings), `npm run format`, `npm run build` all passing.

## Module 5 — Authenticated App Shell (`feature/day1-app-shell`)
- **Status**: Complete
- **Auth Store**: `useAuthStore` (`accessToken`, `user`, `status: 'restoring' | 'authenticated' | 'unauthenticated'`, `setSession`, `setStatus`, `logout`) using `sessionStorage` only (`ulo_access_token`).
- **Route Guard**: `ProtectedRoute` handling `restoring`, `unauthenticated` redirect to `/login`, and `authenticated` outlet.
- **App Shell**: `232px` (`w-sidebar`) `Sidebar` with 3 navigation groups (`Operations`, `Governance`, `Platform`), `Topbar`, and 10 placeholder routes (`/dashboard`, `/people`, `/approvals`, `/access`, `/workflows`, `/policies`, `/audit`, `/residue`, `/integrations`, `/reports`).
- **Verification**: `npm run test` (22/22), `npm run typecheck`, `npm run lint` (0 warnings), `npm run format`, `npm run build` all passing.

## Module 6 — Login UI and Real Authentication (`feature/day1-login-ui`)
- **Status**: Complete
- **UI**: Split-screen `/login` with `.dot-grid-masked` hero panel, Instrument Serif headline `"Every identity. Accounted for."`, monochrome GitHub/Discord/Email/Slack marks, and React Hook Form + Zod sign-in form.
- **Auth Integration**: Real `POST /api/v1/auth/login` and `GET /api/v1/auth/me` via `src/api/auth.ts` (`AuthApiError` with RFC 7807 `401`, `429`, `400` field errors, and network error handling; no mock fallback).
- **Session Restoration**: `SessionRestorer` restores `sessionStorage` JWT on reload via `GET /api/v1/auth/me` and clears invalid/expired tokens on `401`.
- **Verification**: `npm run test` (31/31), `npm run typecheck`, `npm run lint` (0 warnings), `npm run format`, `npm run build` all passing.


# Frontend Day 2 Progress

## Module 1 — Design Reference Audit (`feature/day2-design-reference-audit`)
- **Status**: DONE (`43ba771`)
- **Files**: `docs/DESIGN_REFERENCE_SPEC.md`, `frontend/src/components/brand/OrchestratorLogo.tsx`, `frontend/public/favicon.svg`, `frontend/src/lib/employeeStatus.ts`.
- **Verification**: `npm run test` (31/31), `npm run typecheck`, `npm run lint` passed.

## Module 2 — Public Landing Page (`feature/day2-landing-page`)
- **Status**: DONE (`3760f0f`)
- **Files**: `frontend/src/components/brand/OrchestratorNetworkDiagram.tsx`, `frontend/src/pages/LandingPage.tsx`, `frontend/src/pages/__tests__/LandingPage.test.tsx`, `frontend/src/App.tsx`.
- **Verification**: `npm run test` (32/32), `npm run typecheck`, `npm run lint` passed.

## Module 3–5 — Login Refinement, App Shell & Dashboard (`feature/day2-dashboard`)
- **Status**: DONE (`5aafec3`)
- **Files**: `frontend/src/api/client.ts`, `frontend/src/api/employees.ts`, `frontend/src/api/users.ts`, `frontend/src/api/policies.ts`, `frontend/src/pages/LoginPage.tsx`, `frontend/src/components/layout/{navigation.ts,Sidebar.tsx,Topbar.tsx,AppShell.tsx}`, `frontend/src/pages/DashboardPage.tsx`, `frontend/src/pages/__tests__/DashboardPage.test.tsx`.
- **Verification**: `npm run test` (34/34), `npm run typecheck`, `npm run lint` passed.

## Module 6 — People Directory (`feature/day2-people-directory`)
- **Status**: DONE (`0356ae3`)
- **Files**: `frontend/src/pages/PeoplePage.tsx`, `frontend/src/App.tsx`.
- **Verification**: `npm run typecheck`, `npm run lint` passed.

## Module 6b — Employee Forms (`feature/day2-employee-forms`)
- **Status**: DONE (`dcc10a2`)
- **Files**: `frontend/src/components/people/EmployeeFormDrawer.tsx`, `frontend/src/pages/PeoplePage.tsx`, `frontend/src/pages/__tests__/PeoplePage.test.tsx`.
- **Verification**: `npm run test` (37/37), `npm run typecheck`, `npm run lint` passed.

## Module 7 — Policy Management (`feature/day2-policy-management`)
- **Status**: DONE (`c348545`)
- **Files**: `frontend/src/components/policies/PolicyFormDrawer.tsx`, `frontend/src/pages/PoliciesPage.tsx`, `frontend/src/pages/__tests__/PoliciesPage.test.tsx`, `frontend/src/App.tsx`.
- **Verification**: `npm run test` (40/40), `npm run typecheck`, `npm run lint` passed.

## Module 8 — Policy Simulation (`feature/day2-policy-simulation`)
- **Status**: DONE (`ba8d846`)
- **Files**: `frontend/src/components/policies/PolicySimulationPanel.tsx`, `frontend/src/pages/PoliciesPage.tsx`, `frontend/src/pages/__tests__/PoliciesPage.test.tsx`.
- **Verification**: `npm run test` (41/41), `npm run typecheck`, `npm run lint` passed.

## Module 9 & Visual QA (`feature/day2-visual-qa`)
- **Visual QA (1440px / 820px)**: NOT PERFORMED (no browser/screenshot tooling available in this environment).
- **Workflow Builder (`05-workflow-builder.png`)**: Documented in `docs/DESIGN_REFERENCE_SPEC.md`; preserved for Day 3 (no workflow execution or persistence implemented).
