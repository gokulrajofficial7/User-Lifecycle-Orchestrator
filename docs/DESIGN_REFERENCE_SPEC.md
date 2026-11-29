# Orchestrator — Design Reference Specification

Authoritative visual specification derived from the 8 Orchestrator reference screenshots (`01-login.png` through `07-logo-mark-512.png`) and `PROJECT_CONTEXT.md`.

---

## 1. Brand Identity ("Quiet Control Room")
- **Product Name**: `Orchestrator`
- **Tagline**: `User lifecycle orchestration`
- **Logo Mark (`OrchestratorLogoMark`)**:
  - Dark ink rounded-square container (`#0F172A`, `rx` ~22% of size).
  - White/surface circular orbit ring (`#FFFFFF`, stroke width ~8% of size, centered).
  - Teal central core circle (`#14B8A6`, radius ~15% of size).
  - Small white orbit satellite dot on the upper-right quadrant (~45°).
- **Wordmark (`OrchestratorLogo`)**: `OrchestratorLogoMark` paired with semibold `Orchestrator` in Geist Sans (`#0F172A`).

---

## 2. Colour Tokens (Authoritative)
| Token | Hex | Usage |
|---|---|---|
| `ink` / `primary-text` | `#0F172A` | Primary actions, headings, dark logo container, active sidebar pill |
| `surface` | `#FFFFFF` | Cards, table rows, topbar, sidebar, login right panel, drawers |
| `canvas` | `#F8FAFC` | Application background, login left hero panel, sunken table headers |
| `border-light` | `#E2E8F0` | 1px structural hairlines, card/table/drawer borders |
| `border-medium` | `#CBD5E1` | Input borders, dot-grid dots, dashed connector lines |
| `secondary-text` | `#64748B` | Supporting copy, table sub-labels, muted metadata |
| `status-provisioned` | `#15803D` / `#DCFCE7` / `#22C55E` | Provisioned state |
| `status-pending` | `#B45309` / `#FEF3C7` / `#F59E0B` | Pending Approval / Needs Review |
| `status-revoking` | `#C2410C` / `#FFEDD5` / `#F97316` | Auto-Revoking (1.6s restrained pulse) |
| `status-failed` | `#B91C1C` / `#FEE2E2` / `#EF4444` | Failed / Partial Failure |
| `status-revoked` | `#475569` / `#F1F5F9` / `#94A3B8` | Revoked / Draft |
| `status-syncing` | `#0F766E` / `#CCFBF1` / `#14B8A6` | Syncing / Provisioning / Live state & action accent (1.6s pulse) |

**Visual Discipline**:
- Teal (`#0F766E` / `#14B8A6`) is reserved for meaningful state/action indicators, active tabs, and connector nodes — never decorative gradients.
- No purple/blue neon gradients, no gradient text, no emoji icons.
- `.dot-grid` / `.dot-grid-masked` (`radial-gradient(#CBD5E1 1px, transparent 1px)`, `20px` spacing) is used **only** on the landing hero, login hero panel, and future workflow canvas.
- `.glass` (`white/80` + `backdrop-blur-md` + `1px` border) is used **only** on floating elements.

---

## 3. Typography Hierarchy
- **UI Sans (`Geist Sans`)**: `13px` base (`line-height: 20px`), `font-feature-settings: 'cv02', 'cv03', 'cv04', 'cv11'`.
- **Editorial Serif (`Instrument Serif`)**: Used **only** for large editorial display headlines on the public landing hero and login left panel (`44px–56px`, tight tracking).
- **Technical Mono (`JetBrains Mono Variable`)**: `12px` (`line-height: 18px`) for audit hashes, policy JSON, timestamps, and technical IDs.
- **Tabular Numerals (`.tabular-nums`)**: Applied to all metrics, counts, timestamps, and aligned numbers.

---

## 4. Layout Proportions & Dimensions
- **Sidebar**: Fixed `232px` desktop width (`w-sidebar`), collapsible drawer on `< 1024px` (tablet/mobile).
  - Top: `OrchestratorLogo` + Workspace indicator.
  - Groups: `Overview` (Dashboard), `Identity` (People, Approvals, Access & Expiry), `Governance` (Workflows, Policies, Audit Log, Residue Findings), `Operations` (Integrations, Reports).
  - Bottom: `Settings` (if applicable), current authenticated user (`name`, `role`), `Sign out`.
- **Topbar**: `56px` (`h-14`) height, white surface, `1px` bottom border, breadcrumbs on left, search trigger (`⌘K`) + notifications icon + user avatar/menu on right.
- **StatStrip (`03-dashboard.png`)**: Single horizontal bordered container (`rounded-md border border-border-light bg-surface`) divided internally by `1px` vertical hairlines (`divide-x`), never 4 separate floating cards.
- **DataTable (`03-dashboard.png`, `04-people-with-drawer.png`)**: Compact enterprise row density (`py-2.5 px-4`), initials avatar + name/email stack, `tabular-nums` dates, `Pill` status badges, horizontal overflow wrapper.
- **Drawer (`04-people-with-drawer.png`)**: `520px` desktop width (`w-drawer`), full-width on small screens, `Escape` closes, focus trap, `role="dialog"`, focus restoration on close.
- **Radii**: `6px` (`rounded-sm`), `10px` (`rounded-md`), `16px` (`rounded-lg`).
- **Shadows**: `xs`, `sm`, `md`, `float` matching `tailwind.config.ts`.

---

## 5. Reference-to-Implementation Mapping
| Reference Image | Route / Surface | Day 2 Status |
|---|---|---|
| `01-login.png` | `/login` | Implemented & visually refined (real `POST /api/v1/auth/login` + `GET /api/v1/auth/me`) |
| `02-landing-main-page.png` | `/` | Implemented public landing page with honest capability copy |
| `03-dashboard.png` | `/dashboard` | Implemented with real `GET /api/v1/employees` & `GET /api/v1/policies` derived metrics (zero fake data) |
| `04-people-with-drawer.png` | `/people` | Implemented real directory, filters, `520px` details drawer, RHF+Zod create/edit, safe `DRAFT` delete |
| `05-workflow-builder.png` | `/workflows` (Day 3) | **Preserved for Day 3** — documented below; placeholder remains honest |
| `06-design-system.png` | `/dev/design-system` | Implemented dev-only `"Quiet Control Room"` showcase |
| `07-logo.png`, `07-logo-mark-512.png` | `OrchestratorLogo` / `favicon.svg` | Implemented scalable SVG brand mark |

---

## 6. Day 3 Workflow Builder Preservation (`05-workflow-builder.png`)
Reserved for Day 3 (not implemented on Day 2):
- Central `.dot-grid` React Flow canvas (`280px` `Node` cards with `4px` colored left rail for `Trigger`, `Condition`, `Approval`, `Action`, `Schedule`).
- `320px` right-side inspector with `All (AND)` / `Any (OR)` condition builder and live `Policy JSON` monospace preview.
- Top-bar `Dry-run` toggle, `Simulate`, and `Publish policy` controls, floating bottom-right minimap, and bottom blast-radius summary bar.
