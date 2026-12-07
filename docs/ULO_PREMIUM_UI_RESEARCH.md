# ULO Premium Enterprise UI — Official Design System Research & Baseline Audit

## 1. Visual Reference Analysis (Supplied Assets)
1. **`Teal Electron Orbit Icon.png` (Official ULO Logo)**
   - **Visual anatomy:** Dark teal rounded-square squircle (`#064E48` / `#053B36`), crisp white circular orbit ring, bright turquoise central core (`#14B8A6` / `#00E5C3`), and white orbital electron dot at the upper-right (~1:30–2:00 position).
   - **Integration rule:** Copied verbatim into `frontend/public/ulo-logo.jpg` and rendered without redrawing, distortion, or aspect-ratio stretching across the favicon, sidebar brand lockup, login page, landing page, session-restoring loader, and branded empty states.
2. **`25-audit-log-verified.png` (Audit Log & Enterprise Shell Reference)**
   - **Shell hierarchy:** Slim dark-teal utility bar (`#064E48`) at the very top, slim environment notice strip when applicable, persistent left sidebar (~224–232px) with `Orchestrator / User lifecycle console` lockup, grouped navigation (`Overview`, `Identity`, `Governance`, `Operations`), and bottom user profile + logout trigger.
   - **Topbar & workspace:** Breadcrumbs (`Group / Page`), centered global search trigger (`⌘K`), notifications bell, operator avatar/role badge, full-width workspace with page heading + primary right-aligned action, verification banner, filter bar, dense full-width table, and structured detail inspector with dark `#0F172A` canonical JSON payload block.
3. **`sheet1.png` & `sheet2.png` (Identity Lifecycle & Governance UI Collections)**
   - **Consistent product patterns:** Split-screen login (`"Every identity. Accounted for."` + connected systems diagram), balanced multi-column dashboard KPIs + activity + connector health, full-width employee directory with 520px profile drawer, approval cards + detail panel, access & expiry visualization, 2x2 integration cards, and dark-accented verification/inspection panels.
   - **Scope discipline:** Only real backend-supported routes and data are wired; routes whose backend listing/graph endpoints are not yet exposed (`/workflows`, `/residue`, `/reports`, and individual audit entry listing on `/audit`) remain transparent, honest operational views without fabricated data.

---

## 2. Baseline Project Inspection (Stage 1)
- **Starting Branch:** `ui/premium-interaction-polish` -> branched cleanly to `ui/enterprise-premium-transformation` (preserving all existing uncommitted work).
- **Existing Strengths:** React 18 + TypeScript + Vite + Tailwind CSS + Framer Motion (`SPRING_SNAPPY`, `SPRING_SURFACE`, `REDUCED_TRANSITION`) + TanStack Query + Zustand; 47 passing Vitest tests, 0 TypeScript/ESLint/Prettier errors; WCAG 2.2 focus rings and `prefers-reduced-motion: reduce` CSS enforcement.
- **Identified Gaps:**
  1. `AppShell.tsx` constrains `<main>` content to `max-w-[1360px]` centered (`mx-auto`), leaving wasted horizontal whitespace on `1440px`, `1920px`, and `2560px` viewports.
  2. `OrchestratorLogo.tsx` uses a dark-ink (`#0F172A`) inline SVG approximation rather than the exact supplied `Teal Electron Orbit Icon.png` artwork, and `index.html` points to `/favicon.svg`.
  3. Missing slim enterprise brand utility bar, polished full-viewport responsive grids across `/dashboard`, `/people`, `/approvals`, `/access`, `/policies`, `/integrations`, and `/audit` (which currently uses `PlaceholderPage` despite `GET /api/v1/audit/verify` existing in `AuditController.java`).
  4. Missing purposeful interactive polish: subtle magnetic primary CTA response, restrained click ripple on eligible buttons, subtle 3D perspective tilt on key visual cards/brand diagram, and crisp loading/empty-state branding.

---

## 3. Official Design System Research

### 3.1 Material Design 3 (`https://m3.material.io/`)
- **Official pages inspected:** Motion, Elevation, State Layers, Navigation Drawer specifications via `m3.material.io`.
- **Key principles:** Deceleration easing for entering panels, acceleration for exiting panels; permanent desktop nav sits at `0dp` with structural borders while modal mobile drawers sit at elevated level with scrim; state layers communicate hover/focus/pressed without layout shift.
- **Adopted for ULO:** Persistent bordered desktop sidebar (`0dp`), modal mobile drawer with backdrop scrim, restrained press/hover state feedback, and ripple feedback contained inside eligible buttons.
- **Rejected:** Heavy tonal pill-blob surfaces and oversized floating action buttons that reduce enterprise table density.

### 3.2 Apple Human Interface Guidelines (`https://developer.apple.com/design/human-interface-guidelines/`)
- **Official pages inspected:** Motion, Feedback, Materials, Controls via `developer.apple.com/design/human-interface-guidelines/`.
- **Key principles:** Clarity, deference, and depth; spring physics for tactile direct manipulation; immediate multi-modal feedback; restraint with translucent materials so content remains legible.
- **Adopted for ULO:** Tactile spring drawers/dialogs (`SPRING_SNAPPY` / `SPRING_SURFACE`), crisp hover/active micro-response, subtle frosted glass strictly on floating overlays (`Drawer`, modal scrims), and automatic adaptation to `prefers-reduced-motion`.
- **Rejected:** Translucent liquid-glass surfaces on dense tables or form inputs where contrast and scan speed are critical.

### 3.3 Atlassian Design System (`https://atlassian.design/`)
- **Official pages inspected:** Design Tokens, Side Navigation, Table, Modal Dialog, Buttons via `atlassian.design`.
- **Key principles:** Semantic design tokens (`--color-*`, `--motion-*`), modular grouped side navigation, right-aligned actions in bounded modals/drawers, left/header-aligned primary actions on full pages, numeric column alignment.
- **Adopted for ULO:** Grouped 4-section sidebar (`Overview`, `Identity`, `Governance`, `Operations`), right-aligned modal/drawer footer actions, tabular numerals in metric strips and tables.
- **Rejected:** Multi-level nested drill-down sidebars (ULO's flat 4-group architecture is faster to scan).

### 3.4 Shopify Polaris (`https://polaris.shopify.com/`)
- **Official pages inspected:** Index Table, Index Filters, Card, Frame & Navigation via `polaris.shopify.com`.
- **Key principles:** Scannable index tables paired with unified search/filter toolbars, clean card containers separating grouped settings/metrics against a neutral canvas, and an App Frame managing persistent topbar/sidebar/toasts.
- **Adopted for ULO:** Neutral `#F8FAFC` canvas with `#FFFFFF` elevated cards (`1px` `#E2E8F0` border), filter toolbars above full-width `DataTable` views, and unified `AppShell` frame.
- **Rejected:** Heavy mobile-first card-stacking everywhere on desktop at the expense of tabular comparison.

### 3.5 IBM Carbon Design System (`https://carbondesignsystem.com/`)
- **Official pages inspected:** UI Shell, 2x Grid, Layering, Motion, Data Table via `carbondesignsystem.com`.
- **Key principles:** Persistent UI Shell header + left nav + contextual right panel; fluid grid filling available enterprise screen width so data tables are never artificially cramped; "productive" fast motion (`90ms–220ms`) for operational tools; explicit surface layering.
- **Adopted for ULO:** Full-viewport fluid workspace removing the artificial `1360px` cap, Carbon-inspired productive motion timings (`90ms` press, `120ms` fast hover, `160ms` popover, `220ms` panel), and dense full-width tables.
- **Rejected:** 16-column rigid gutter math where Tailwind CSS Grid `minmax(0, 1fr)` + responsive `xl`/`2xl` columns are cleaner.

### 3.6 Microsoft Fluent 2 (`https://fluent2.microsoft.design/`)
- **Official pages inspected:** Elevation, Motion, Acrylic, Navigation & Drawers via `fluent2.microsoft.design`.
- **Key principles:** Elevation conveyed through crisp hairline borders + subtle shadows; drawers that adapt cleanly between wide viewports and mobile overlay sheets; functional, velocity-matched motion.
- **Adopted for ULO:** Layered shadows (`shadow-xs`, `shadow-sm`, `shadow-md`, `shadow-float`) paired with `1px` borders, and responsive `Drawer` widths (`520px` desktop, `100%` mobile).
- **Rejected:** Heavy Acrylic blur across persistent sidebars that can hurt GPU compositing on lower-end enterprise laptops.

### 3.7 GitHub Primer (`https://primer.style/`)
- **Official pages inspected:** DataTable, ActionMenu, Focus states, Status labels via `primer.style`.
- **Key principles:** Explicit row density, trailing action columns, focus recovery when dynamic items close/disappear, and status indicators pairing color + dot + explicit text label (never color alone).
- **Adopted for ULO:** `Pill` status badges with icon/dot + text, focus restoration on `Drawer` and `ConfirmDialog` close, and clear `focus-visible` teal rings (`2px`) on interactive triggers.
- **Rejected:** Making non-interactive rows focusable.

### 3.8 Ant Design (`https://ant.design/`)
- **Official pages inspected:** Layout, Table, Drawer, Modal, Form via `ant.design`.
- **Key principles:** Drawers preferred over blocking modals for entity inspection and create/edit forms tied to table rows so operators retain list context; compact `ConfirmDialog` modals reserved for destructive/irreversible decisions.
- **Adopted for ULO:** `Drawer` for employee profile inspection, employee creation, and policy editing; `ConfirmDialog` for destructive actions (delete draft, revoke, reject).
- **Rejected:** Heavy global CSS overrides; ULO uses scoped Tailwind tokens.

### 3.9 WCAG 2.2 (`https://www.w3.org/TR/WCAG22/`)
- **Official criteria inspected:** `2.4.11 Focus Not Obscured (Minimum)`, `2.4.13 Focus Appearance`, `2.5.8 Target Size (Minimum >= 24x24 CSS px)`, `2.3.3 Animation from Interactions`.
- **Adopted for ULO:** `>= 2px` high-contrast `focus-visible:ring-accent-teal` outlines, `scroll-margin-top` / sticky-header clearance, `>= 24x24px` (typically `32px–44px`) pointer targets, and disabling magnetic/3D tilt/ripple animations under `prefers-reduced-motion: reduce`.

### 3.10 Core Web Vitals (`https://web.dev/articles/vitals`) & MDN (`https://developer.mozilla.org/`)
- **Official pages inspected:** `web.dev/articles/vitals` (LCP, INP, CLS, compositor-only `transform`/`opacity` animations) and MDN (`perspective`, `prefers-reduced-motion`, `pointer-events`).
- **Adopted for ULO:** Animate only GPU-composited `transform` and `opacity` (zero layout-shifting `width`/`height`/`top`/`left` animations); never delay LCP hero rendering; keep magnetic/3D pointer tracking scoped to individual interactive elements on `pointer: fine` devices only (no global `mousemove` listeners).
