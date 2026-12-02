# SmartShop Design System — MASTER

> **Project**: SmartShop Multi-Vendor E-Commerce Marketplace  
> **Status**: Active Foundation (RV-05A)  
> **Reference**: `docs/08-UI-UX-Design.md`, `frontend/src/index.css`

---

## 1. Visual Direction & Principles

- **Personality**: Trust-First Marketplace — clean, high-clarity, product- and review-centric interface designed for fast scanning and confident purchasing decisions.
- **Consistency**: All Customer, Seller, and Admin pages inherit this single Design System. Do not invent per-page color schemes or ad-hoc typography.
- **No Raw Hex in Components**: Always consume semantic Tailwind tokens (`bg-primary`, `text-foreground`, `bg-card`, `text-star-filled`, `border-border`, etc.).

---

## 2. Color Tokens

### Brand & Surface
| Token | CSS Variable | Value | Usage |
|---|---|---|---|
| Background | `--background` | `#f8fafc` | Page canvas |
| Foreground | `--foreground` | `#0f172a` | Primary body & headings (contrast >= 15:1) |
| Card / Surface | `--card` | `#ffffff` | Product cards, review cards, dialogs |
| Muted Surface | `--muted` | `#f1f5f9` | Secondary panels, seller reply background, skeleton |
| Muted Text | `--muted-foreground` | `#475569` | Timestamps, captions, secondary metadata |
| Primary | `--primary` | `#2563eb` | Primary CTAs, active filter states, links |
| Primary Hover | `--primary-hover` | `#1d4ed8` | Hover state for primary actions |
| Secondary | `--secondary` | `#eff6ff` | Subtle blue tint badges & active pills |
| Secondary Text | `--secondary-foreground` | `#1e40af` | Text on secondary tint |
| Border / Input | `--border` / `--input` | `#e2e8f0` / `#cbd5e1` | Dividers, card outlines, form inputs |

### Semantic & Rating Tokens
| Token | CSS Variable | Value | Usage |
|---|---|---|---|
| Success | `--success` | `#16a34a` | Delivered badges, positive confirmations |
| Warning | `--warning` | `#d97706` | Pending/warning alerts |
| Error / Destructive | `--destructive` | `#dc2626` | Error alerts, validation errors |
| Info | `--info` | `#0284c7` | Informational banners |
| Star Filled | `--star-filled` | `#f59e0b` | Active rating stars & distribution bars |
| Star Empty | `--star-empty` | `#cbd5e1` | Unfilled rating stars |

---

## 3. Typography

- **Font Family**: `'Geist Variable', Inter, system-ui, sans-serif` (`--font-sans`).
- **Numeric Alignment**: Use `tabular-nums` for prices, star averages (`4.7`), review counts, and pagination indicators.
- **Scale**:
  - Page / Section Title: `text-lg` to `text-2xl`, `font-semibold`, `tracking-tight`, `leading-snug`
  - Card / Subsection Title: `text-base`, `font-semibold`, `leading-snug`
  - Body Copy: `text-sm` (`14px`) to `text-base` (`16px`), `leading-relaxed` (`1.625`)
  - Metadata / Caption: `text-xs` (`12px`), `text-muted-foreground` (avoid `< 12px` for readable content)

---

## 4. Spacing, Radius, Shadow & Breakpoints

- **Radius**: Base `--radius: 0.625rem` (`10px`), `--radius-md` (`8px`), `--radius-lg` (`10px`), `--radius-xl` (`14px`).
- **Spacing**: 4px base grid (`gap-2` = `8px` minimum between adjacent touch targets; `p-4`/`p-5`/`p-6` card padding; `space-y-6` section rhythm).
- **Shadows**: Restrained elevation (`shadow-xs` / `shadow-sm` on cards, `shadow-lg` reserved for modals/lightboxes).
- **Responsive Breakpoints** (Tailwind mobile-first):
  - Mobile base: `< 640px` (single-column stack, full-width scrollable/wrapped filter chips)
  - `sm` (`640px`): two-column metadata & compact inline actions
  - `md` (`768px`) / `lg` (`1024px`): split summary + distribution layout, multi-column product/review grids
  - `xl` (`1280px`): max container width without horizontal overflow (`min-width: 320px`)

---

## 5. Core UI Components & States

- **Components**: `Button`, `Input`, `Label`, `Card`, `Badge`, `Alert`, `Skeleton`, `Dialog`/`Modal`, `Tabs`/Filter Chips, Toast/Feedback Banner.
- **Interactive States**:
  - **Touch Target**: Minimum `44×44px` (`min-h-11` / `min-w-11` or `size-11`) on clickable filter chips, pagination buttons, icon buttons, and lightbox controls.
  - **Focus**: Visible `focus-visible:ring-3 focus-visible:ring-ring/50` — never suppress focus outlines.
  - **Hover**: Subtle border/surface shift (`hover:border-primary/40`, `hover:bg-accent`) without layout shift.
  - **Disabled**: `disabled:opacity-50 disabled:pointer-events-none`.
  - **Loading / Empty / Error**: Every async section must provide Skeleton loading, clear Empty state, and Error alert with Retry action.

---

## 6. Motion & Accessibility

- **Global Motion**: Wrapped in `<MotionConfig reducedMotion="user">` in `App.jsx`.
- **Transitions**: Purposeful, short (`150ms–220ms`), GPU-composited (`opacity`, `transform`) for list swaps, collapsible comments, and lightbox open/close. Avoid continuous looping animations or layout-thrashing height/width animations.
- **Accessibility**: Semantic headings (`h2`/`h3`), descriptive `alt` text on review images, `aria-label` on all icon-only buttons, `aria-pressed` on toggle filter buttons, full keyboard support (`Tab`, `Enter`, `Escape` in lightbox).
