# ULO Official UI Interaction & Micro-Interaction Research

**Research Date**: 2026-12-01  
**Scope**: Official design-system motion, state-layer, elevation, and interaction accessibility guidelines for User Lifecycle Orchestrator (ULO).

---

## 1. Research Methodology

Official primary documentation was inspected across 8 enterprise design systems plus W3C WCAG 2.2 and Google web.dev Core Web Vitals. Findings below separate **published guidelines** from **ULO project decisions**.

---

## 2. Findings by Official Design System

1. **IBM Carbon Design System** (`https://carbondesignsystem.com/`)
   - *Principles & Motion*: Distinguishes **Productive** (fast, subtle, task-focused) from **Expressive** motion. Publishes `duration-fast-01` (`70ms`), `duration-fast-02` (`110ms`), `duration-moderate-01` (`150ms`), `duration-moderate-02` (`240ms`), and Productive curves: standard `cubic-bezier(0.2, 0, 0.38, 0.9)`, entrance `cubic-bezier(0, 0, 0.38, 0.9)`, exit `cubic-bezier(0.2, 0, 1, 0.9)`.
   - *Adopt for ULO*: Productive motion style for all governance tables, forms, filters, and drawers.
   - *Do Not Copy*: Expressive `400ms–700ms` dramatic expansions on routine console actions.

2. **GitHub Primer** (`https://primer.style/`)
   - *Component & Motion*: Buttons transition only `color, background-color, box-shadow, border-color` at `80ms–100ms` (`cubic-bezier(0.33, 1, 0.68, 1)`), with `:active { transition: none }` for instant press response and `:focus-visible` outlines.
   - *Adopt for ULO*: Targeted `transition-property` (avoid `transition: all`) and `:focus-visible` offset focus rings.
   - *Do Not Copy*: Primer-specific neutral/green colour palette.

3. **Atlassian Design System** (`https://atlassian.design/`)
   - *Motion & Elevation*: `xxshort` (`50ms`), `xshort` (`100ms`), `short` (`150ms`), `motion.easing.out.practical` (`cubic-bezier(0.4, 1, 0.6, 1)`). Flat default surfaces, `raised` elevation for interactive cards, `overlay` elevation for dialogs/menus, and offset `3:1` focus rings.
   - *Adopt for ULO*: Flat inline controls + subtle `raised` shadow only on interactive cards + offset focus rings.

4. **Material Design 3** (`https://m3.material.io/`)
   - *Motion & States*: Short durations (`50/100/150/200ms`), emphasized decelerate (`cubic-bezier(0.05, 0.7, 0.1, 1)`), state layers (`8%` hover, `10%` focus/pressed).
   - *Adopt for ULO*: Short `100–200ms` timing bands and decelerating entrances.
   - *Do Not Copy*: Ripple/state-layer overlays and M3 Expressive bouncy springs.

5. **Microsoft Fluent 2** (`https://fluent2.microsoft.design/`)
   - *Motion & States*: Functional, rapid state transitions (`Fast Out, Slow In` for enter/focus; `Slow Out, Fast In` for exit/rest) mapped to semantic tokens.
   - *Adopt for ULO*: Semantic CSS custom properties for motion durations and easing.

6. **Shopify Polaris** (`https://polaris.shopify.com/`)
   - *Motion & Tables*: `100ms` press, `200ms` hover (`cubic-bezier(0.25, 0.1, 0.25, 1)`), subtle table row hover.
   - *Do Not Copy*: Hover-to-reveal essential row actions (harms touch and keyboard discoverability).

7. **Ant Design** (`https://ant.design/`)
   - *Motion*: Natural, performant, concise (`100–200ms` micro, `300–400ms` structural).
   - *Do Not Copy*: Click `Wave` DOM-injection ripple effect (unnecessary DOM mutation and playful aesthetic).

8. **Apple Human Interface Guidelines** (`https://developer.apple.com/design/human-interface-guidelines/`)
   - *Reduced Motion*: Replace spatial x/y/z translations with simple opacity fades, tighten springs to remove bounce, and avoid animating blur/depth layers when Reduce Motion is active.
   - *Adopt for ULO*: Fade-only fallback in `Drawer`, `ConfirmDialog`, `ToastContainer`, and `0.01ms` CSS reduced-motion override.

9. **WCAG 2.2** (`https://www.w3.org/TR/WCAG22/`) & **web.dev** (`https://web.dev/articles/vitals`)
   - *Accessibility*: `2.3.3` Animation from Interactions (`prefers-reduced-motion`), `2.4.7` Focus Visible, `4.1.3` Status Messages (`role="status"` / `role="region"`).
   - *Performance*: Animate only compositor-friendly properties (`transform`, `opacity`) alongside lightweight `color`/`background-color`/`border-color`/`box-shadow`; never animate `width`, `height`, `top`, or `left` so `INP <= 200ms` and `CLS <= 0.1` remain protected.

---

## 3. Recommended ULO Interaction Principles & Token System

- **Durations**:
  - `--motion-press`: `90ms` (active press scale/feedback)
  - `--motion-fast`: `120ms` (button/nav/input hover & focus transitions)
  - `--motion-popover`: `160ms` (dropdowns, small popovers, toasts)
  - `--motion-panel`: `220ms` (drawers, dialogs)
- **Easing**:
  - `--ease-standard`: `cubic-bezier(0.2, 0, 0.38, 0.9)` (Carbon Productive standard)
  - `--ease-enter`: `cubic-bezier(0.05, 0.7, 0.1, 1)` (decelerating entrance)
  - `--ease-exit`: `cubic-bezier(0.2, 0, 1, 0.9)` (accelerating exit)
- **Component Recommendations**:
  - `Button`: Targeted transition (`color, background-color, border-color, box-shadow, transform`) at `120ms`; subtle `-1px` hover lift + `shadow-sm` on enabled primary/secondary/danger; `active:scale-[0.985]` press (`90ms`) with zero layout shift; disabled buttons have zero hover/active motion.
  - Interactive cards (`IntegrationsPage` cards, clickable `DashboardPage` attention rows): subtle border-color & `shadow-sm` -> `shadow-md` hover transition; static `StatStrip` stays flat and non-clickable.
  - `Sidebar` / `Topbar`: `120ms` background & icon color transition; active nav item retains clear dark ink pill (`bg-ink text-surface`).
  - Form controls: `120ms` border-color & ring transition to `accent-teal`.
  - `ConfirmDialog` / `Drawer`: Retain `SPRING_SNAPPY` / `SPRING_SURFACE` with `useReducedMotion()` fade fallback + focus restoration on close.
  - `DataTable`: `120ms` subtle row hover (`hover:bg-canvas/80`) only on clickable rows (`onRowClick`), keeping static tables calm.
