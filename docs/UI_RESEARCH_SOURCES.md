# ULO UI Research Sources

**Access Date**: 2026-11-30  
**Purpose**: Official primary-source documentation verified for `docs/PRODUCT_UI_STANDARDS.md`. Random blog posts and unofficial token aggregators were excluded. Where an official source does not publish a directly comparable numeric value, it is marked `UNVERIFIED`.

---

## 1. Accessibility & Performance Standards

| Standard | Official Page Title | Official URL | Verified Values / Criteria | Relevance to ULO |
|---|---|---|---|---|
| **WCAG 2.2** | Web Content Accessibility Guidelines (WCAG) 2.2 — W3C Recommendation | `https://www.w3.org/TR/WCAG22/` | **1.4.3 Contrast (Minimum) (AA)**: 4.5:1 normal text, 3:1 large text (18pt / 24px or 14pt / 18.66px bold). **1.4.10 Reflow (AA)**: No 2D scrolling at 320 CSS px width (vertical content) or 256 CSS px height (horizontal content), except 2D data tables/diagrams. **2.4.11 Focus Not Obscured (Minimum) (AA)**: Focused element not entirely hidden by sticky/fixed author content. **2.5.8 Target Size (Minimum) (AA)**: At least 24x24 CSS px (or 24px diameter spacing exception). | Mandatory baseline for all ULO pages, forms, tables, drawers, and navigation. |
| **WCAG 2.2 Understanding** | Understanding SC 1.4.3, 1.4.10, 2.4.11, 2.5.8 | `https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html` `https://www.w3.org/WAI/WCAG22/Understanding/reflow.html` `https://www.w3.org/WAI/WCAG22/Understanding/focus-not-obscured-minimum.html` `https://www.w3.org/WAI/WCAG22/Understanding/target-size-minimum.html` | Clarifies exceptions (logotypes, inactive controls, 2D data tables) and 24px target-spacing circle rule. | Governs ULO `DataTable`, compact action buttons, sticky `Topbar`, and mobile reflow. |
| **Core Web Vitals** | Web Vitals — web.dev (Google) | `https://web.dev/articles/vitals` | Evaluated at 75th percentile of page loads: **LCP** <= 2.5s (Good), <= 4.0s (Needs Improvement), > 4.0s (Poor); **INP** <= 200ms (Good), <= 500ms (Needs Improvement), > 500ms (Poor); **CLS** <= 0.1 (Good), <= 0.25 (Needs Improvement), > 0.25 (Poor). | Performance targets for ULO Vite bundle, font loading, and React rendering. |

---

## 2. Official Design Systems Researched

| Design System | Official Starting URL | Verified Published Values | Unverified / Not Directly Comparable | Relevance to ULO |
|---|---|---|---|---|
| **Material Design 3 (Google)** | `https://m3.material.io/` | Window size classes: Compact (`< 600dp`), Medium (`600–839dp`), Expanded (`840–1199dp`), Large (`1200–1599dp`), Extra-large (`1600dp+`). Spacing: `8dp` base scale with `4dp` micro-increments. Touch targets: minimum `48x48dp` with at least `8dp` separation. | Single fixed web desktop button height across all densities (`UNVERIFIED` as one universal number). | Informs ULO touch target sizing on mobile/tablet and `4px`/`8px` spacing discipline. |
| **Apple Human Interface Guidelines** | `https://developer.apple.com/design/human-interface-guidelines/` | Hit targets: minimum `44x44pt` (`60x60pt` on visionOS). Typography: SF Pro system stack with Dynamic Type scaling (supporting 200%+ enlargement). Spacing: `8pt` grid alignment, `12pt–24pt` control separation. | Web CSS breakpoints (`UNVERIFIED` — platform-native iOS/macOS guidelines). | Informs ULO minimum touch hit areas on mobile/tablet and 200% text scaling. |
| **Atlassian Design System** | `https://atlassian.design/` | Spacing: `8px` base unit (`space.100 = 8px / 0.5rem`), `4px` half-step (`space.050`), up to `space.1000 = 80px`. Typography: Atlassian Sans (from Inter Variable) & Atlassian Mono (from JetBrains Mono); minor third (~1.2) scale rounded to 4px; headings ~1.2x line-height, body ~1.5x. Breakpoints: `xxs` `0px`, `xs` `480px` (`30rem`), `sm` `768px` (`48rem`), `md` `1024px` (`64rem`), `lg` `1440px` (`90rem`), `xl` `1768px` (`110.5rem`). | Single fixed input height in px (`UNVERIFIED` — token-driven via spacing). | Strongest structural parallel for ULO's B2B SaaS governance tables, drawers, and `JetBrains Mono` usage. |
| **Shopify Polaris** | `https://polaris.shopify.com/` | Tokenized CSS custom properties (`--p-*`) via `@shopify/polaris-tokens`; `4px/8px` spacing grid (`--p-space-400 = 1rem / 16px`); system/Inter sans-serif stack for merchant admin; border-radius tokens (`--p-border-radius-100` to `300`, e.g. `12px–16px` for cards/surfaces). | Exact default button height in px (`UNVERIFIED` on overview page). | Informs ULO CSS custom property naming and dense admin table ergonomics. |
| **IBM Carbon Design System** | `https://carbondesignsystem.com/` | 2x Grid: `8px` square mini unit, 16-column fluid grid. Breakpoints: `xsm` `0–320px`, `sm` `320–672px`, `md` `672–1056px`, `lg` `1056–1312px`, `xlg` `1312–1584px`, `max` `1584px+`. Spacing: multiples of 2, 4, 8 (`$spacing-03 = 8px`, `$spacing-05 = 16px`). Typography: IBM Plex Sans / Mono; Productive type set uses `14px` base; Expressive uses `16px` base. | Single default border-radius (`UNVERIFIED` — Carbon favors sharp `0px` by default). | Informs ULO's dual Productive (console) vs. Expressive (landing/login hero) typography strategy. |
| **Microsoft Fluent 2** | `https://fluent2.microsoft.design/` | `4px` spacing grid (`2, 4, 6, 8, 12, 16, 20, 24, 32, 40, 48, 64px`). Web type ramp: Caption `10px/14px`, Body `14px/20px`, Subtitle `20px/28px`, Title `28px/36px`, Display `40px+`; weights 400, 600, 700. Corner radius: None `0px`, Small `2px`, Medium `4px` (buttons/inputs), Large `8px`, X-Large `12px` (cards/flyouts), Circle `50%`. | Fixed universal web breakpoint table (`UNVERIFIED`). | Informs ULO's `4px` micro-spacing and restrained corner-radius hierarchy. |
| **GitHub Primer** | `https://primer.style/` | `rem`-based typography with unitless line-heights aligned to `4px` grid. Control sizes: `small` `28px` (`~12px` font), `medium` default `32px` (`~14px` font), `large` `40px` (`~16px` font). | Single fixed card radius (`UNVERIFIED`). | Directly validates ULO's compact `32px–36px` / `40px` interactive control sizing for technical admin workflows. |
| **Ant Design (v5.x)** | `https://ant.design/` | `fontSize: 14px` base; `controlHeight: 32px` default (`24px` compact, `40px` large); `8px` grid base; `borderRadius: 6px` default for cards/inputs/buttons. | Multi-script Indic font guidance (`UNVERIFIED`). | Validates ULO's `6px` base control radius (`rounded-sm`) and compact enterprise density. |

---

## 3. Font Licensing & Script Coverage Verification

| Font Family | Licence | Script Coverage Verified | ULO Role |
|---|---|---|---|
| **Geist Sans** (`@fontsource/geist-sans`) | **SIL Open Font License 1.1 (OFL-1.1)** | Latin / Latin-ext (no Indic scripts). | Primary UI sans-serif (`13px–14px` console, headings). |
| **Instrument Serif** (`@fontsource/instrument-serif`) | **SIL Open Font License 1.1 (OFL-1.1)** | Latin / Latin-ext (no Indic scripts). | Editorial display serif — **strictly** landing hero and login hero headlines. |
| **JetBrains Mono Variable** (`@fontsource-variable/jetbrains-mono`) | **SIL Open Font License 1.1 (OFL-1.1)** | Latin, Cyrillic, Vietnamese, Greek (no Indic scripts). | Monospace for audit hashes, policy JSON, timestamps, and IDs. |
| **Noto Sans + Indic Fallbacks** (`Noto Sans`, `Noto Sans Devanagari`, `Noto Sans Tamil`, `Noto Sans Telugu`, `Noto Sans Malayalam`, `Noto Sans Kannada`) | **SIL Open Font License 1.1 (OFL-1.1)** | Full Unicode coverage across Latin and major Indian scripts (Devanagari, Tamil, Telugu, Malayalam, Kannada, etc.). | Documented system/fallback stack (`'Geist Sans', 'Noto Sans', 'Noto Sans Devanagari', 'Noto Sans Tamil', system-ui, sans-serif`) so future Indian-language localisation renders without tofu boxes. |
