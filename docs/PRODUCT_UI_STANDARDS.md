# User Lifecycle Orchestrator — Product UI Standards & Design Rulebook

**Version**: 1.0 (Master Product Design Rulebook)  
**Status**: Authoritative for all ULO frontend pages and components  
**Sources**: Verified in [docs/UI_RESEARCH_SOURCES.md](./UI_RESEARCH_SOURCES.md)  

Every numeric or normative value in this document is explicitly classified as:
- **REQUIREMENT**: Mandatory rule from an applicable standard (e.g., WCAG 2.2 AA).
- **PUBLISHED GUIDELINE**: Value explicitly published by a named official design system or W3C/web.dev specification.
- **RECOMMENDATION**: Project-specific default selected for User Lifecycle Orchestrator (ULO).

---

## 1. Six Product Design Principles

1. **Clarity over Ornamentation**: Identity governance operators (`HR_ADMIN`, `MANAGER`) make high-consequence access decisions. Every surface must prioritize scannable hierarchy, explicit status labels, and tabular numerals over decorative gradients or visual clutter.
2. **Consistency Across Every Surface**: All routes (`/`, `/login`, `/dashboard`, `/people`, `/approvals`, `/access`, `/workflows`, `/policies`, `/audit`, `/residue`, `/integrations`, `/reports`, `/settings`) consume one centralized semantic token system and shared component primitives.
3. **Accessible by Default (WCAG 2.2 AA)**: Keyboard navigation, visible focus rings, `>= 4.5:1` text contrast, `>= 3:1` interactive UI component contrast, `>= 24x24px` minimum targets (with `>= 40–44px` touch comfort on mobile), and `prefers-reduced-motion` support are mandatory, not optional polish.
4. **Responsive Without Data Loss**: Layouts adapt cleanly from `320px` mobile to `2560px` ultrawide displays without horizontal page overflow, clipped controls, or hiding critical governance columns.
5. **Trust and Security Transparency**: Never fabricate metrics, never reveal whether an email exists on failed auth, never expose secrets in UI/logs, and always show honest loading, empty, and error states.
6. **Immediate, Restrained Functional Feedback**: Actions produce clear state transitions (inline validation, loading buttons, toasts, audit-backed status pills) without motion that blocks or delays operator workflows.

---

## 2. Foundations

### 2.1 Layout & Breakpoints

| Breakpoint Name | Width Range | Classification | Grid Columns | Gutter | Outer Page Padding | Sidebar Behaviour | Max Content Width |
|---|---|---|---|---|---|---|---|
| **Mobile** (`base` / `< 640px`) | `320px – 639px` | **RECOMMENDATION** (aligned with WCAG 1.4.10 `320px` reflow) | `4` | `16px` | `16px` | Hidden off-canvas drawer (`280px` max) opened via topbar menu button | `100%` |
| **Small / Large Mobile** (`sm`) | `640px – 767px` | **RECOMMENDATION** (Tailwind `sm` default) | `8` | `16px` | `20px` | Off-canvas drawer | `100%` |
| **Tablet** (`md`) | `768px – 1023px` | **PUBLISHED GUIDELINE** (Atlassian `sm: 768px`) | `8` | `20px` | `24px` | Off-canvas drawer (`232px`–`280px`) | `100%` |
| **Desktop** (`lg`) | `1024px – 1439px` | **PUBLISHED GUIDELINE** (Atlassian `md: 1024px`) | `12` | `24px` | `28px` | Fixed `232px` left sidebar | `1280px` |
| **Wide Desktop** (`xl` / `2xl`) | `1440px+` (`1440px–2560px+`) | **PUBLISHED GUIDELINE** (Atlassian `lg: 1440px`) | `12` | `24px` | `32px` | Fixed `232px` left sidebar | `1360px` (centered inside main pane so lines never over-stretch on `1920px–2560px`) |

- **Nested Container Rules** (**RECOMMENDATION**): Cards, `StatStrip`, and `DataTable` wrappers use `min-w-0` and `w-full` inside flex/grid parents so wide tables scroll inside their own `overflow-x-auto` container rather than expanding the page beyond `100vw`.

### 2.2 Spacing (`4px` Base Unit)

Aligned with **PUBLISHED GUIDELINE** (Microsoft Fluent 2 `4px` grid; Material Design 3 `4dp`/`8dp` increments; Atlassian `8px` base with `4px` half-step):

| Token | Value | Classification | Usage |
|---|---|---|---|
| `--space-1` | `4px` (`0.25rem`) | **PUBLISHED GUIDELINE** | Icon-to-label micro-gaps, tight badge padding |
| `--space-2` | `8px` (`0.5rem`) | **PUBLISHED GUIDELINE** | Inline control gaps, compact form helper spacing |
| `--space-3` | `12px` (`0.75rem`) | **RECOMMENDATION** | Input horizontal padding, compact card padding |
| `--space-4` | `16px` (`1rem`) | **PUBLISHED GUIDELINE** | Standard form field vertical gap, mobile page padding |
| `--space-5` | `20px` (`1.25rem`) | **RECOMMENDATION** | Card/drawer internal padding on mobile/tablet |
| `--space-6` | `24px` (`1.5rem`) | **PUBLISHED GUIDELINE** | Section gaps, desktop card/drawer padding |
| `--space-8` | `32px` (`2rem`) | **PUBLISHED GUIDELINE** | Major page section separation, desktop outer padding |
| `--space-12` | `48px` (`3rem`) | **RECOMMENDATION** | Hero vertical rhythm, empty-state vertical padding |

- **Dense Data-Table Spacing** (**RECOMMENDATION**): Header cells `10px 16px`, body cells `10px 16px` (`12px 16px` on comfortable/touch viewports).

### 2.3 Radius

Preserves existing ULO radii (**RECOMMENDATION**, consistent with Ant Design `6px` base):
- `--radius-sm`: `6px` — Buttons, inputs, selects, small badges, filter chips.
- `--radius-md`: `10px` — Cards, `StatStrip`, `DataTable` container, dropdowns, toasts.
- `--radius-lg`: `16px` — Modals, large hero/feature containers, logo mark container (`22%` proportional).
- `--radius-pill`: `9999px` — Status `Pill`, avatars, toggle switches.

### 2.4 Elevation

Preserves ULO's restrained shadow system (**RECOMMENDATION**):
- `--shadow-flat`: `none` (default for structural containers bordered by `1px solid var(--color-border-light)`).
- `--shadow-xs`: `0 1px 0 rgba(15, 23, 42, 0.04)` (buttons, inputs).
- `--shadow-sm`: `0 1px 2px rgba(15, 23, 42, 0.06), 0 0 0 1px var(--color-border-light)` (cards, `StatStrip`).
- `--shadow-md`: `0 4px 12px -2px rgba(15, 23, 42, 0.08), 0 0 0 1px var(--color-border-light)` (popovers, dropdowns).
- `--shadow-float`: `0 24px 48px -12px rgba(15, 23, 42, 0.18), 0 0 0 1px rgba(15, 23, 42, 0.06)` (drawers, modals, floating toasts).

### 2.5 Z-Index Layers

Named semantic layers (**RECOMMENDATION** — components must never use arbitrary `z-[999]`):
- `--z-base`: `0`
- `--z-sticky`: `20` (sticky topbar, sticky table headers)
- `--z-sidebar`: `30` (desktop sidebar)
- `--z-dropdown`: `40` (select menus, popovers)
- `--z-tooltip`: `45`
- `--z-drawer`: `50` (mobile nav drawer, 520px detail drawer)
- `--z-modal`: `60` (`ConfirmDialog`, blocking modals)
- `--z-toast`: `70` (`ToastContainer`)
- `--z-critical`: `80` (skip-to-content link, critical offline/session banner)

---

## 3. Typography System

### 3.1 Font Families, Licences & Multi-Script Fallbacks

- **Primary UI Sans**: `'Geist Sans', 'Noto Sans', 'Noto Sans Devanagari', 'Noto Sans Tamil', 'Noto Sans Telugu', 'Noto Sans Malayalam', 'Noto Sans Kannada', system-ui, -apple-system, sans-serif` — **SIL Open Font License 1.1** (`@fontsource/geist-sans`, self-hosted).
- **Editorial Display Serif** (Landing hero & Login hero headline ONLY): `'Instrument Serif', Georgia, serif` — **SIL Open Font License 1.1** (`@fontsource/instrument-serif`, self-hosted).
- **Monospace** (Audit hashes, policy JSON, timestamps, IDs): `'JetBrains Mono Variable', ui-monospace, SFMono-Regular, Menlo, monospace` — **SIL Open Font License 1.1** (`@fontsource-variable/jetbrains-mono`, self-hosted).
- **Script Coverage Note**: Geist Sans, Instrument Serif, and JetBrains Mono cover Latin/Latin-ext (and Cyrillic/Vietnamese/Greek for JetBrains Mono); they do **not** include Indic glyphs. The `Noto Sans` + Indic fallback stack ensures future Indian-language translations render via OS-installed Noto/system fonts without tofu boxes.
- **Loading & `font-display`**: Self-hosted via `@fontsource` (`font-display: swap` built into `@fontsource` CSS) with zero external Google Fonts network requests.

### 3.2 Complete Responsive Type Scale

> **Important Refinement over Day 2**: Day 2 set `html { font-size: 13px }`, which caused `rem`-based Tailwind utilities (`text-sm`, `text-base`, `text-lg`) and login form labels/inputs to render ~19% smaller than standard `16px` web defaults. Setting `html { font-size: 16px }` while keeping dense console table cells at `13px` (`text-[13px]`) and standard body/form controls at `14px` (**PUBLISHED GUIDELINE**: IBM Carbon Productive `14px`, Ant Design `14px`, Fluent 2 Body `14px`, GitHub Primer `medium` `14px`) preserves console density while fixing undersized login/form typography (**RECOMMENDATION**).

| Style | Desktop | Mobile (`< 640px`) | Line Height | Weight | Letter Spacing | Classification | Usage |
|---|---|---|---|---|---|---|---|
| `display` | `52px` (`3.25rem`) | `34px` (`2.125rem`) | `1.06` | `400` | `-0.02em` | **RECOMMENDATION** | `Instrument Serif` Landing/Login hero headline only |
| `h1` | `26px` (`1.625rem`) | `22px` (`1.375rem`) | `1.25` | `600` | `-0.02em` | **RECOMMENDATION** | Page titles (`Dashboard`, `People`, `Approvals`, etc.) |
| `h2` | `20px` (`1.25rem`) | `18px` (`1.125rem`) | `1.3` | `600` | `-0.015em` | **PUBLISHED GUIDELINE** (Fluent 2 Subtitle `20px`) | Section headings, drawer titles |
| `h3` | `16px` (`1rem`) | `15px` (`0.9375rem`) | `1.4` | `600` | `-0.01em` | **RECOMMENDATION** | Card headers, sub-sections |
| `h4` | `14px` (`0.875rem`) | `14px` | `1.45` | `600` | `0` | **RECOMMENDATION** | Form group headers, inspector headers |
| `h5` | `13px` (`0.8125rem`) | `13px` | `1.45` | `600` | `0` | **RECOMMENDATION** | Compact sub-headers |
| `h6` | `12px` (`0.75rem`) | `12px` | `1.4` | `600` | `0.04em` | **RECOMMENDATION** | Uppercase sidebar group labels (`Overview`, `Identity`) |
| `body-lg` | `16px` (`1rem`) | `15px` (`0.9375rem`) | `1.55` | `400` | `0` | **PUBLISHED GUIDELINE** (Carbon Expressive `16px`) | Hero subcopy, login lead paragraph |
| `body` | `14px` (`0.875rem`) | `14px` | `1.5` | `400` | `0` | **PUBLISHED GUIDELINE** (Carbon Productive / Ant Design / Fluent 2 `14px`) | Forms, paragraphs, drawers, standard UI |
| `small` | `13px` (`0.8125rem`) | `13px` | `1.45` | `400` | `0` | **RECOMMENDATION** | Dense `DataTable` cells, sidebar nav items |
| `caption` | `12px` (`0.75rem`) | `12px` | `1.4` | `400` | `0` | **RECOMMENDATION** | Helper text, timestamps, metadata (minimum text size) |
| `button` | `14px` (`0.875rem`) | `14px` | `1.25` | `500` | `0` | **RECOMMENDATION** | Primary/Secondary/Ghost/Danger buttons (`13px` for `sm` table buttons) |
| `label` | `13px` (`0.8125rem`) | `13px` | `1.35` | `500` | `0` | **RECOMMENDATION** | Form field labels |
| `code` | `12px` (`0.75rem`) | `12px` | `1.5` | `400` | `0` | **RECOMMENDATION** | `JetBrains Mono` hashes, JSON, IDs |

- **Rules**: Minimum body text size `12px` (`caption`), standard body/form `14px`. Max readable prose line length `65ch` (`~600px`). Always apply `.tabular-nums` on metrics, counts, timestamps, and IDs. Use `overflow-wrap: anywhere` / `break-words` on long emails, hashes, and URLs.

---

## 4. Colour System & Measured WCAG 2.2 Contrast

### 4.1 Semantic Tokens

- **Brand**: `--color-primary` `#0F172A` (`ink`), `--color-primary-hover` `#1E293B`, `--color-primary-active` `#020617`, `--color-accent-teal` `#0F766E`, `--color-accent-teal-glow` `#14B8A6` (state/indicator only), `--color-accent-teal-soft` `#CCFBF1`.
- **Neutrals**: `--color-canvas` `#F8FAFC`, `--color-surface` `#FFFFFF`, `--color-surface-sunken` `#F1F5F9`, `--color-border-light` `#E2E8F0` (structural hairlines), `--color-border-medium` `#CBD5E1` (decorative grid/dividers), `--color-border-control` `#64748B` (interactive input/checkbox boundaries requiring `3:1` WCAG 1.4.11 non-text contrast).
- **Text**: `--color-text-primary` `#0F172A`, `--color-text-secondary` `#475569` (upgraded from `#64748B` for high-comfort `7.58:1` readability on small text where appropriate), `--color-text-muted` `#64748B` (`4.76:1` on `#FFFFFF`, `4.55:1` on `#F8FAFC`), `--color-text-inverse` `#FFFFFF`.
- **Semantic Status**: `Provisioned` (`#15803D` / `#DCFCE7` / `#22C55E`), `Pending Approval` (`#B45309` / `#FEF3C7` / `#F59E0B`), `Auto-Revoking` (`#C2410C` / `#FFEDD5` / `#F97316`), `Failed` (`#B91C1C` / `#FEE2E2` / `#EF4444`), `Revoked` (`#475569` / `#F1F5F9` / `#94A3B8`), `Syncing` (`#0F766E` / `#CCFBF1` / `#14B8A6`).

### 4.2 Measured WCAG 2.2 AA Contrast Table

Calculated via WCAG 2.2 relative luminance formula:

| Pair | Foreground | Background | Measured Ratio | WCAG 2.2 AA Requirement | Result |
|---|---|---|---|---|---|
| Primary text on Surface | `#0F172A` | `#FFFFFF` | **17.85:1** | `>= 4.5:1` (SC 1.4.3) | **PASS** |
| Primary text on Canvas | `#0F172A` | `#F8FAFC` | **17.06:1** | `>= 4.5:1` (SC 1.4.3) | **PASS** |
| Text Soft on Surface | `#475569` | `#FFFFFF` | **7.58:1** | `>= 4.5:1` (SC 1.4.3) | **PASS** |
| Text Muted on Surface | `#64748B` | `#FFFFFF` | **4.76:1** | `>= 4.5:1` (SC 1.4.3) | **PASS** |
| Text Muted on Canvas | `#64748B` | `#F8FAFC` | **4.55:1** | `>= 4.5:1` (SC 1.4.3) | **PASS** |
| Inverse text on Ink | `#FFFFFF` | `#0F172A` | **17.85:1** | `>= 4.5:1` (SC 1.4.3) | **PASS** |
| Teal accent on Surface | `#0F766E` | `#FFFFFF` | **5.47:1** | `>= 4.5:1` (SC 1.4.3) | **PASS** |
| Provisioned Pill | `#15803D` | `#DCFCE7` | **4.57:1** | `>= 4.5:1` (SC 1.4.3) | **PASS** |
| Pending Approval Pill | `#B45309` | `#FEF3C7` | **4.51:1** | `>= 4.5:1` (SC 1.4.3) | **PASS** |
| Auto-Revoking Pill | `#C2410C` | `#FFEDD5` | **4.52:1** | `>= 4.5:1` (SC 1.4.3) | **PASS** |
| Failed Pill | `#B91C1C` | `#FEE2E2` | **5.30:1** | `>= 4.5:1` (SC 1.4.3) | **PASS** |
| Revoked Pill | `#475569` | `#F1F5F9` | **6.92:1** | `>= 4.5:1` (SC 1.4.3) | **PASS** |
| Syncing Pill | `#0F766E` | `#CCFBF1` | **4.86:1** | `>= 4.5:1` (SC 1.4.3) | **PASS** |
| Input boundary (`border-control`) | `#64748B` | `#FFFFFF` | **4.76:1** | `>= 3.0:1` (SC 1.4.11) | **PASS** |
| Focus ring (`#0F766E`) on Surface | `#0F766E` | `#FFFFFF` | **5.47:1** | `>= 3.0:1` (SC 1.4.11) | **PASS** |

- **Finding**: `#CBD5E1` on `#FFFFFF` measures `1.48:1` (FAILS WCAG 1.4.11 `3:1` for active form input boundaries). Therefore, interactive inputs/checkboxes use `#94A3B8`/`#64748B` on hover/default or `#0F766E` on focus, keeping `#CBD5E1` strictly for decorative dividers and `.dot-grid` dots.
- **Dark Mode**: **Future-ready only (NOT implemented)**. Token structure supports future `[data-theme="dark"]` mapping; do not claim dark mode support until implemented and contrast-tested.
- **Colour is Never the Only Signal**: Every status `Pill`, alert, toast, and validation error pairs colour with explicit text labels and/or Lucide icons (`role="alert"` / `aria-live`).

---

## 5. Component Standards

### 5.1 Buttons (`Button.tsx`)
- **Variants**: `primary` (`bg-ink text-surface hover:bg-slate-800`), `secondary` (`bg-surface border border-border-medium text-ink hover:bg-canvas`), `ghost` (`text-secondary-text hover:bg-canvas hover:text-ink`), `danger` (`bg-surface border border-red-300 text-status-failed-text hover:bg-status-failed-bg`), `icon` (square `>= 36x36px` desktop, `>= 44x44px` mobile).
- **Sizes**:
  - `sm`: height `32px` (table/toolbar actions), `px-3`, `text-[13px]`.
  - `md` (default): height `40px` (`h-10`) on forms/drawers (**RECOMMENDATION** aligned with GitHub Primer `large: 40px` & WCAG 2.5.8 `>= 24px`), `px-4`, `text-sm` (`14px`).
  - `lg`: height `44px` (`h-11`), `px-5`, `text-sm` (`14px`) — primary auth CTA & mobile touch comfort (Apple HIG `44pt`).
- **States**: Default, Hover, Focus (`focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#0F766E] focus-visible:ring-offset-2`), Active (`active:scale-[0.99]`), Disabled (`opacity-50 cursor-not-allowed`), Loading (`disabled={true}` + `Loader2` spinner + `aria-busy="true"`).

### 5.2 Form Controls & Forms
- **Inputs / Selects / Textareas**: Height `40px` (`h-10`, `44px` on `lg`/auth), `px-3.5`, `rounded-sm` (`6px`), `text-sm` (`14px`), `1px` border (`#CBD5E1` resting with `#64748B` hover/focus-ready contrast, `#0F766E` focus ring, `#B91C1C` error border).
- **Checkboxes / Radios / Switches**: Minimum `24x24px` clickable target wrapper (WCAG 2.5.8 **REQUIREMENT**), `44x44px` touch area on mobile.
- **Form Rules**: Top-aligned labels (`13px` medium, `6px` bottom gap), explicit required indicator (`*` with `aria-required="true"`), inline Zod validation on blur/submit, `aria-invalid="true"` + `aria-describedby` linking to field error (`role="alert"`), duplicate submission blocked while `isSubmitting`.

### 5.3 Data & Content Components (`StatStrip`, `DataTable`, `Pill`, `EmptyState`, `Skeleton`)
- **Tables**: Header `40px` (`bg-canvas text-xs font-medium uppercase tracking-wider`), row `48px–52px`, cell padding `12px 16px`, keyboard-accessible sort buttons (`aria-sort`), wrapped in `overflow-x-auto` with `min-w-[640px]` or card-stacked mobile layout so columns are never clipped.
- **Status Pills**: `inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium` with `6px` dot + text label.

### 5.4 Overlays & Navigation (`Drawer`, `ConfirmDialog`, `Toast`, `Sidebar`, `Topbar`)
- **Drawer**: `520px` desktop (`max-w-full w-full sm:w-[520px]`), `100vw` on mobile (`< 640px`), `role="dialog" aria-modal="true"`, `Escape` closes, backdrop click closes, focus moves into drawer on open and restores to trigger on close.
- **Modal / ConfirmDialog**: `max-w-[440px] w-[calc(100vw-32px)]`, `rounded-lg` (`16px`), `p-6`.
- **Navigation**: `Sidebar` `232px` fixed on `lg+` (`>= 1024px`), collapsible slide-over drawer on `< 1024px` (`md`/`sm`/mobile) triggered by `Topbar` hamburger button (`44x44px` target). `Topbar` `56px` (`h-14`) sticky with `Skip to main content` link as first focusable element.

---

## 6. Login & Authentication Page Standards

- **Selected Default Layout**: **Split-Screen Two-Panel Composition** (**RECOMMENDATION** preserving `01-login.png` and connected-systems visual).
- **Desktop (`>= 1024px`)**: `50% / 50%` (or `52% / 48%`) balanced split inside `min-h-screen`. Left panel (`bg-canvas dot-grid-masked`) houses `OrchestratorLogo`, `Instrument Serif` headline `"Every identity. Accounted for."` (`44px–52px`), `body-lg` (`16px`) description (`max-w-[46ch]`), and proportional `OrchestratorNetworkDiagram` (`max-w-[440px]`). Right panel (`bg-surface`) centers the login form (`max-w-[400px] w-full`, `p-8 sm:p-10`) with `h-11` (`44px`) inputs and `h-11` (`44px`) primary Submit button.
- **Tablet (`768px – 1023px`)**: Stacked or compact two-panel (`lg:grid-cols-2` stacks to single column below `1024px` so panels never collide or clip).
- **Mobile (`< 768px`)**: Single-column vertical flow. Compact header with `OrchestratorLogo` + concise headline (`34px`) + `14px–15px` subcopy; network diagram hidden or scaled down to a compact badge strip so the **Sign in** form appears prominently above the fold without horizontal overflow; `pb-[env(safe-area-inset-bottom)]`.
- **Auth Copy & Security**: Generic `401` message (`"Invalid email or password."` — never reveals whether an account exists); `autocomplete="email"` and `autocomplete="current-password"`; password visibility toggle with `aria-label` (`Show password` / `Hide password`); paste never blocked.

---

## 7. Accessibility, Responsive, Motion, Content & Performance

- **Accessibility (WCAG 2.2 AA)**: Verified criteria `1.4.3` (`4.5:1` / `3:1`), `1.4.11` (`3:1` UI), `1.4.10` (Reflow at `320px`), `2.4.7` (Focus Visible), `2.4.11` (Focus Not Obscured), `2.5.8` (Target Size `>= 24px`). Test plan combines `axe`, Lighthouse, keyboard-only Tab/Escape/Enter walkthrough, NVDA/VoiceOver check, `200%` zoom, and `320px` reflow.
- **Motion**: `150ms` hover (`ease-out`), `200ms–250ms` drawer/modal transitions, `1.6s` live pulse on active `Syncing`/`Auto-Revoking` dots only. `@media (prefers-reduced-motion: reduce)` disables all non-essential animations.
- **Content & Localisation**: Calm, direct, enterprise IGA tone. Dates in `YYYY-MM-DD` / `tabular-nums`, Indian Rupee (`₹`) or USD where configured, layout containers avoid fixed pixel heights on text so future Indian-language translations can wrap naturally.
- **Performance (Core Web Vitals)**:
  - **PUBLISHED GUIDELINE** (`web.dev`): `LCP <= 2.5s`, `INP <= 200ms`, `CLS <= 0.1` (75th percentile).
  - **RECOMMENDATION** (ULO Vite budgets): Route-level `React.lazy` code-splitting for authenticated pages, initial JS chunk `< 250KB` gzipped, CSS `< 30KB` gzipped, self-hosted `.woff2` fonts.

---

## 8. Standard Pages & States

Every ULO route (`/`, `/login`, `/dashboard`, `/people`, `/approvals`, `/access`, `/workflows`, `/policies`, `/audit`, `/residue`, `/integrations`, `/reports`, `/settings`) plus fallback error states (`404`, `500`, `Offline`) must provide:
1. Responsive page header (`h1` + primary action wrapping cleanly on mobile).
2. `Skeleton` loading state matching layout geometry (prevents CLS).
3. Actionable `EmptyState` with icon, concise title, description, and optional CTA.
4. Honest `ErrorState` banner with retry action (never silent failure or fake data).

---

## 9. Design Token Implementation Kit (Diff vs. Existing)

| Category | Existing (`tailwind.config.ts` / `index.css`) | Proposed (`PRODUCT_UI_STANDARDS.md`) | Status |
|---|---|---|---|
| Base `html` font-size | `13px` | `16px` (`1rem`), console tables at `13px`, body/forms at `14px` | **UPDATED** (fixes undersized `rem` UI & login typography) |
| Primary / Surface / Canvas | `#0F172A` / `#FFFFFF` / `#F8FAFC` | Preserved + CSS custom properties in `:root` | **PRESERVED** |
| Control Border | `#CBD5E1` (`1.48:1`) | `--color-border-control: #94A3B8` / `#64748B` on focus/active | **NEW** (WCAG 1.4.11) |
| Teal Accent | `status.syncing` only | `--color-accent-teal: #0F766E` for focus rings & active tabs | **UPDATED** |
| Z-Index Scale | Ad-hoc (`z-40`, `z-50`) | Named layers `--z-sticky`..`--z-critical` | **NEW** |
| Font Stack | `Geist Sans`, `system-ui` | Adds `Noto Sans` + Indic fallbacks | **UPDATED** |

---

## 10. Component & One-Page Release Checklists

- **Component Checklist**: Every shared component (`Button`, `Input`, `Select`, `DataTable`, `Drawer`, `ConfirmDialog`, `Pill`, `StatStrip`, `Toast`, `Sidebar`, `Topbar`) must pass: height/target `>= 24px` (`>= 40px` primary forms), `>= 4.5:1` text contrast, visible focus ring, `Escape` / `Tab` keyboard handling, `aria-*` semantics, loading/disabled/error states, and `320px` reflow.
- **One-Page UI Review Checklist**: Before release, verify: (1) Zero arbitrary hex colours outside tokens, (2) `1440px`, `1024px`, `768px`, `390px`, `320px` no horizontal page overflow, (3) Keyboard-only navigation & focus not obscured by sticky topbar, (4) `prefers-reduced-motion` honoured, (5) `npm run test`, `typecheck`, `lint`, `format`, `build` all green.

---

## 11. Design System Comparison Appendix

| Dimension | Material Design 3 | IBM Carbon | Atlassian | GitHub Primer | Fluent 2 | Ant Design 5 | **ULO Default (RECOMMENDATION)** |
|---|---|---|---|---|---|---|---|
| **Base Font Size** | `UNVERIFIED` | `14px` Productive / `16px` Expressive (**PUBLISHED**) | `14px` (`UNVERIFIED` exact px) | `14px` (`medium`, **PUBLISHED**) | `14px` Body (**PUBLISHED**) | `14px` (**PUBLISHED**) | **`14px` UI/Forms, `13px` dense tables** |
| **Button Height** | `UNVERIFIED` | `UNVERIFIED` | Spacing-driven | `28/32/40px` (**PUBLISHED**) | Density-driven | `24/32/40px` (**PUBLISHED**) | **`32px` sm / `40px` md / `44px` lg** |
| **Touch Target** | `48x48dp` (**PUBLISHED**) | `UNVERIFIED` | `UNVERIFIED` | `UNVERIFIED` | `UNVERIFIED` | `UNVERIFIED` | **`>= 24px` min (WCAG 2.2), `44px` mobile** |
| **Base Grid** | `4dp` / `8dp` (**PUBLISHED**) | `8px` 2x Grid (**PUBLISHED**) | `8px` (`4px` half) (**PUBLISHED**) | `4px` (**PUBLISHED**) | `4px` (**PUBLISHED**) | `8px` (**PUBLISHED**) | **`4px` micro / `8px` macro** |
| **Radius** | `UNVERIFIED` | `0px` default | `UNVERIFIED` | `UNVERIFIED` | `4px` controls, `12px` cards (**PUBLISHED**) | `6px` (**PUBLISHED**) | **`6px` / `10px` / `16px`** |
| **Breakpoints** | `<600/840/1200/1600dp` (**PUBLISHED**) | `320/672/1056/1312/1584px` (**PUBLISHED**) | `480/768/1024/1440/1768px` (**PUBLISHED**) | `UNVERIFIED` | `UNVERIFIED` | `UNVERIFIED` | **`640 / 768 / 1024 / 1440px`** |

---

## 12. Open Design Decisions (Max 5)

1. **Dark Mode Priority**: *Default*: Light mode only for v1 (tokens ready for future dark mode). *Impact*: Avoids maintaining unverified contrast pairs across two themes.
2. **Mobile Table Presentation**: *Default*: Horizontal scroll container (`overflow-x-auto`) with sticky first column/clear touch affordance rather than hiding columns. *Impact*: Preserves all governance fields on small screens.
3. **Indian-Language UI Rollout**: *Default*: English UI with `Noto Sans` Indic fallback stack documented; i18n string extraction deferred until multi-language scope is approved. *Impact*: Zero premature translation maintenance.
