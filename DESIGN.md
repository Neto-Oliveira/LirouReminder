# Design System: LirouReminder
**Project ID:** `liroureminder-web-v0.5.0` (Local-First Android Companion & Documentation Site — Stitch-Ready Source of Truth)

> **Stitch Integration Note:** Stitch MCP is not connected in this environment. This document follows the semantic `design-md` structure so future Stitch iterations can reference it directly alongside the production static site in `docs/`.

---

## 1. Visual Theme & Atmosphere

LirouReminder feels like a **quiet, well-lit study desk at dawn**: structured, calm, tactile, and unhurried. Designed for people managing daily medication schedules, variable weekday routines, academic assessments, and executive-function friction (including ADHD time blindness and low-energy days), the interface deliberately avoids loud gamification, red warning streaks, or visual clutter.

- **Mood:** Calm, grounded, tactile, editorial, trustworthy, and reassuring.
- **Density:** Breathable and scannable. Generous whitespace separates each concept so only one focal action competes for attention at any moment.
- **Craft Philosophy:** High-contrast geometric typography paired with whisper-soft layered shadows, subtle hairline borders, and warm amber punctuation (`#FF8600`) reserved strictly for focus states, active moments, and gentle visual signposts. Both light and dark themes are treated as first-class surfaces with independently verified WCAG AA+ contrast.

---

## 2. Color Palette & Roles

### Light Mode (Default Daylight Theme)

| Descriptive Name | Hex / Value | Functional Role |
| :--- | :--- | :--- |
| **Deep Indigo Ink** | `#27187E` | Primary brand identity, headline ink, primary button fill, and high-emphasis showcase bands (12.5:1 on white; 11.1:1 on platinum). |
| **Midnight Indigo Hover** | `#1B0F60` | Pressed and hover surface for primary buttons and strong interactive emphasis (14.8:1 with white text). |
| **Cobalt Indigo Text** | `#3C50C2` | Accessible light-mode text accent for highlighted display phrases, inline links, active labels, and kickers (6.6:1 on white; 5.9:1 on platinum). |
| **Vivid Cornflower** | `#758BFD` | Graphical brand accent, progress bars, active indicator borders, timeline connectors, and icon fills (non-text graphics >= 3:1). |
| **Soft Periwinkle** | `#AEB8FE` | Gentle decorative rings, subtle icon halos, dark-band eyebrows, and soft highlight accents. |
| **Periwinkle Wash** | `#EAEDFF` | Soft tinted card surface for featured Bento tiles, completed states, and calm callout banners. |
| **Crisp Platinum** | `#F1F2F6` | Primary page canvas background; cool off-white that reduces glare compared to stark `#FFFFFF`. |
| **Pure Paper White** | `#FFFFFF` | Elevated card surfaces, phone screen canvas, toggle switches, and clean release panels. |
| **Slate Indigo Muted** | `#4B4A67` | Secondary body copy, helper text, and metadata labels (8.3:1 on white; 7.4:1 on platinum). |
| **Warm Princeton Orange** | `#FF8600` | Signature warm spark: keyboard focus rings, eyebrow accent bars, active notification dots, and "Próximo" status highlights. Never paired with white text; always paired with Deep Indigo Ink (`#27187E`, 5.3:1) or used on Soft Amber Wash. |
| **Soft Amber Wash** | `#FFF1E0` | Tinted background for warm status chips ("Modo leve", "Próxima dose"), paired with Deep Burnt Amber (`#9A4D00`, 5.8:1) or Deep Indigo Ink (`#27187E`, 11.4:1). |
| **Hairline Indigo Border** | `rgba(39, 24, 126, 0.12)` | Crisp 1px structural dividers and card outlines that keep layers distinct without heavy boxes. |

### Dark Mode (Night-Friendly Midnight Theme)

| Descriptive Name | Hex / Value | Functional Role |
| :--- | :--- | :--- |
| **Dark Midnight Surface** | `#13102B` | Primary page canvas background in dark mode; deep indigo-tinted slate rather than harsh pure black. |
| **Elevated Indigo Card** | `#1F1C3D` | Primary card surface, header glass backdrop, phone screen interior, and release panels. |
| **Raised Dusk Surface** | `#2A2650` | Secondary interactive containers, nested list items, inactive chips, and switch tracks. |
| **Crisp Platinum Ink** | `#F1F2F6` | Primary headline and body ink in dark mode (15.8:1 on `#13102B`; 12.9:1 on `#1F1C3D`). |
| **Soft Lavender Muted** | `#C9CBE4` | Secondary body copy and metadata labels (11.5:1 on `#13102B`; 9.4:1 on `#1F1C3D`). |
| **Soft Periwinkle Accent** | `#AEB8FE` | Accessible links, highlighted headline lines, active borders, and kickers (9.5:1 on `#13102B`; 7.8:1 on `#1F1C3D`). |
| **Vivid Cornflower CTA** | `#758BFD` | Luminous primary action button fill in dark mode, paired with Dark Midnight ink (`#13102B`, 5.6:1 contrast). |
| **Soft Peach Amber** | `#FFB35C` | Warm dark-mode highlight text for active badges and "Próximo" pills (9.1:1 on `#1F1C3D`). |
| **Hairline Periwinkle Border** | `rgba(174, 184, 254, 0.18)` | Crisp dark-mode separators ensuring cards and interactive tiles never blur into the canvas. |

### Semantic Heatmap Scale (Guilt-Free Consistency Grid)

Designed to distinguish **unscheduled days** from **days you showed up**, with clear perceptual steps in both themes:
- **Unscheduled / Rest Day:** Light `#E7EAF4` (dashed/soft border) · Dark `#28244B`
- **Light / Low-Energy Appearance (Level 1):** Light `#CFD7FF` · Dark `#3B4280`
- **Partial Day (Level 2):** Light `#9BA9FE` · Dark `#5567C9`
- **Complete Day (Level 3):** Light `#576EEB` · Dark `#758BFD`
- **Full Routine + Medication (Level 4):** Light `#27187E` · Dark `#AEB8FE`

---

## 3. Typography Rules

Zero external font requests are made; the site uses a crisp, native geometric sans-serif system stack that loads instantaneously and aligns naturally with Android and desktop environments.

- **Font Stack:** `"Segoe UI Variable", "Segoe UI", "Avenir Next", -apple-system, BlinkMacSystemFont, "Helvetica Neue", system-ui, sans-serif`
- **Display & Headings (`h1`, `h2`, `h3`):**
  - Tight editorial letter-spacing (`-0.035em` on `h1` and `h2`; `-0.02em` on `h3`) paired with firm line-height (`1.08`–`1.18`) for authoritative visual anchors.
  - Hero `h1`: `clamp(2.5rem, 5.2vw, 4.4rem)`, Bold (`760`), balanced wrapping (`text-wrap: balance`).
  - Section `h2`: `clamp(1.95rem, 3.6vw, 3.1rem)`, Bold (`740`).
  - Card `h3`: `1.25rem`–`1.35rem`, Semi-Bold (`700`).
- **Body Copy:**
  - Base `16px` (`1rem`), Regular (`400`–`450`), generous leading (`1.65`) and readable measure (`max-width: 60ch` on prose blocks).
- **Eyebrows & Micro-Labels:**
  - Uppercase `0.75rem` (`12px`), Extra-Bold (`750`), tracked out (`0.12em`), always anchored by a short Warm Princeton Orange horizontal pill (`24px x 3px`).
- **Tabular Numerals:**
  - `font-variant-numeric: tabular-nums` applied to all medication times (`08:00`, `14:00`), countdowns (`7 dias`), progress counters (`18 dias`), and file sizes so dynamic updates never jitter horizontally.

---

## 4. Component Stylings

- **Buttons:**
  - Subtly rounded rectangular pills (`14px` corner radius) with a minimum touch height of `48px` (`44px` for compact header CTAs).
  - Primary Light: Deep Indigo Ink (`#27187E`) fill with Pure White (`#FFFFFF`) text and a soft indigo drop shadow (`0 10px 24px rgba(39, 24, 126, 0.20)`). Hover lifts `-2px` gently without shifting layout.
  - Primary Dark: Vivid Cornflower (`#758BFD`) fill with Dark Midnight (`#13102B`) ink for high legibility and calm luminescence.
  - Secondary / Ghost: Crisp 1px hairline border over transparent or surface fill, darkening border on hover.
  - Disabled (e.g., `"APK em breve"`): Muted surface, `0.62` opacity, `not-allowed` cursor, and explicit status copy underneath.
- **Cards & Bento Containers:**
  - Generously rounded corners (`24px` for Bento cards and release cards; `32px` for full-width showcase panels).
  - Pure Paper White (`#FFFFFF`) in light mode and Elevated Indigo Card (`#1F1C3D`) in dark mode, always defined by a `1px` hairline border and whisper-soft ambient shadow (`0 12px 32px rgba(39, 24, 126, 0.06)`).
- **Interactive Stories Phone Mockup & Auto-Hiding Floating Dock:**
  - Sculpted Android device shell (`40px` outer bezel radius, `30px` inner screen radius) with subtle multi-layer hardware shadow, speaker capsule, and top status bar.
  - Swipeable horizontal track (`touch-action: pan-y`) displaying the 4 live modules (`Medicação`, `Rotina`, `Avaliações`, `Histórico`), paired with accessible `44px x 44px` previous/next arrow controls and keyboard arrow support. Inactive slides use `inert` and `aria-hidden="true"` so keyboard Tab traversal never jumps off-screen.
  - **Auto-Hiding Floating Icon Dock:** Centered pill (`999px` full pill radius) floating `20px` above the bottom screen edge with frosted backdrop blur (`blur(12px)`). Displays 4 icon-only module tabs (`44px x 44px`); illuminates clearly during swipe, tap, hover, or keyboard focus, and settles into a quiet translucent veil (`opacity: 0.16`) `1.6s` after interaction ends.
- **Interactive Module Switches & Filter Chips:**
  - Pill-shaped chips (`999px` radius) and weekday selector chips with a consistent `min-height: 44px` touch target across both the phone mockup and page controls.
  - Accessible toggle switches (`role="switch"`) sized `52px x 30px` inside a `>= 56px` tall clickable row, transitioning smoothly from muted slate to Deep Indigo / Vivid Cornflower with an elevated white thumb.
- **Focus & Accessibility States:**
  - High-visibility `3px solid #FF8600` focus-visible outline with `3px` offset across every interactive control in both light and dark modes.
  - All icons are crisp local or inline SVGs (`stroke-width: 1.8`, rounded caps/joins); zero emojis used as structural UI icons.

---

## 5. Layout Principles

- **Grid & Container:** Centered layout container capped at `1180px` (`width: min(calc(100% - 48px), 1180px)` on desktop, `32px` total gutter on mobile).
- **Spacing Rhythm:** Strict `8px` spacing system (`8px`, `16px`, `24px`, `32px`, `48px`, `72px`, `104px`). Section vertical padding scales from `104px` on desktop down to `68px` on mobile.
- **Page Choreography:**
  1. **Sticky Frosted Header (`76px`)**: Logo mark + 4 scannable anchors + Theme Toggle + Mobile Drawer.
  2. **Asymmetric Two-Column Hero**: `1.08fr` editorial copy & trust strip on the left, `0.92fr` interactive Android Stories phone mockup on the right.
  3. **Asymmetric 12-Column Bento Grid (`#modulos`)**: `7 + 5` top row (Medicação + Rotina), `5 + 7` bottom row (Avaliações + Histórico), collapsing smoothly to 2 columns at `<= 1040px` and 1 column at `<= 820px`.
  4. **Deep Indigo Check-in Showcase (`#checkin`)**: 3-step horizontal timeline (`09:00` → `09:30` → `Dia registrado`) + grounded Consenso Internacional de TDAH 2026 callout card.
  5. **Interactive Module Configurator (`#personalize`)**: 2-column split pairing live module toggles with a real-time miniature app preview.
  6. **GitHub Releases Download Panel (`#download`)**: 2-column release card wired dynamically to public GitHub Releases API.
  7. **Calm Footer**: Brand wordmark, privacy & GitHub links, and synced theme toggle.
- **Responsive & Motion Safeguards:**
  - Verified zero horizontal overflow at `360px`, `768px`, and `1440px`.
  - `@media (prefers-reduced-motion: reduce)` disables non-essential transitions and smooth scrolling immediately.

---

## 6. Design System Notes for Stitch

Use the block below directly when prompting Stitch to generate new screens, companion marketing visuals, or Android UI explorations consistent with LirouReminder `v0.5.0`:

```text
Design System — LirouReminder (v0.5.0):
- Atmosphere: Calm, tactile, editorial personal organization app for Android (medication, per-weekday routine, exam micro-steps, guilt-free history). Spacious whitespace, low cognitive load, zero gamification clutter, zero red warning streaks.
- Light Mode Palette: Canvas Crisp Platinum (#F1F2F6), elevated cards Pure Paper White (#FFFFFF), featured tint Periwinkle Wash (#EAEDFF), primary ink & CTA Deep Indigo Ink (#27187E), accessible accent text Cobalt Indigo (#3C50C2), graphical accent Vivid Cornflower (#758BFD), muted copy Slate Indigo (#4B4A67), warm micro-accent Princeton Orange (#FF8600) paired only with Deep Indigo ink or Soft Amber Wash (#FFF1E0).
- Dark Mode Palette: Canvas Dark Midnight (#13102B), cards Elevated Indigo (#1F1C3D), nested tiles Raised Dusk (#2A2650), primary ink Crisp Platinum (#F1F2F6), secondary ink Soft Lavender (#C9CBE4), luminous CTA Vivid Cornflower (#758BFD) with #13102B ink, accent text Soft Periwinkle (#AEB8FE), warm highlight Soft Peach Amber (#FFB35C).
- Typography: Clean geometric system sans-serif ("Segoe UI Variable", system-ui), tight display tracking (-0.035em), bold 740-760 display headlines, 16px/1.65 readable body copy, tabular-nums for all times and counters.
- Shape & Elevation: 24px generously rounded Bento cards, 14px tactile buttons (48px min height), full-pill chips and floating Stories dock (999px), 1px hairline borders, whisper-soft indigo-tinted shadows.
- Signature Mobile Pattern: Horizontal Stories-style 4-screen swipe navigation (Medicação, Rotina, Avaliações, Histórico) with an auto-hiding frosted floating icon-only indicator pill at the bottom edge.
- Accessibility: WCAG AA >= 4.5:1 text contrast in both modes, 44px+ touch targets, crisp 1.8px stroke SVG icons only (no emoji icons), visible #FF8600 focus rings, and non-drag button/keyboard alternatives for all swipe views.
```
