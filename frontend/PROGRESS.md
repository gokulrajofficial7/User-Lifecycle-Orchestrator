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
