# spotr theme

The single source of truth for how spotr looks and sounds. Read this before any UI work (step 3 of the gate in [CLAUDE.md](../CLAUDE.md)).
Built from **ui-ux-pro-max** (palette, type and UX rules), **better-ui** (exact surface and icon values) and **vercel-react-best-practices** (rendering rules).
Note: the ui-ux-pro-max search tool needs Python, which isn't installed, so the choices come from its data files and built-in rules, not its generator.

Change a value **here first**, then mirror it in `spotr-web/src/index.css`. Components use tokens, never raw hex.

---

## 1. Personality

Gym energy, Gen Z minimal. Calm dark surfaces, one loud accent (lime), numbers that read at a glance.
- **Owner dashboard:** a tool used daily at a front desk. Dense enough to scan 50 members, never cluttered. Laptop and phone.
- **Member pages:** a phone in a gym bag. Big type, one main action per screen ("check in", "renew").
- **Public gym page:** the gym's shop window. Its own name and photos lead; spotr stays in the footer.

## 2. Colour tokens (master table)

Two themes, **system / light / dark** (PRD-009). This table is the master: `spotr-web/src/index.css` mirrors it value for value (dark = the `@theme` defaults, light = `:root[data-theme="light"]` overrides). Change it here first.

| Token (Tailwind) | Dark | Light | Use |
|---|---|---|---|
| `ink` | `#0f0f10` | `#f6f6f2` | Page background |
| `surface` | `#18181b` | `#ffffff` | Cards, sheets, table rows, sidebar |
| `surface-2` | `#222226` | `#eeeee9` | Inputs, raised elements, hover fill |
| `line` | `rgb(255 255 255 / 0.08)` | `rgb(15 15 16 / 0.10)` | Dividers |
| `text` | `#fafafa` | `#0f0f10` | Primary text |
| `text-muted` | `rgb(250 250 250 / 0.64)` | `rgb(15 15 16 / 0.68)` | Secondary text, labels |
| `text-faint` | `rgb(250 250 250 / 0.40)` | `rgb(15 15 16 / 0.48)` | Timestamps, placeholders, input borders (never for content that must be read) |
| `fr` | `#c6f432` | `#0f0f10` | Main **fill**: primary buttons, selected chips, tags. Default black + lime (PRD-010 Q5): lime in dark, near-black in light. A gym or person can replace it (PRD-010) |
| `on-fr` | `#0f0f10` | `#c6f432` | Text and icons on the main fill. With brand or personal colours: the accent, shaded until it reads on the fill (PRD-010 Q10) |
| `accent` | `#c6f432` | `#4d6b00` | Lime as **text, icon or focus ring**: links, the active menu item, highlighted numbers, the wordmark dot; with chosen colours also the text on buttons |
| `ok` | `#c6f432` | `#3f6b00` | Active members, paid |
| `warn` | `#ffb547` | `#a5560a` | Expiring soon, partly paid |
| `danger` | `#ff6b6b` | `#c92a2a` | Expired, overdue, destructive actions |
| `info` | `#7c9cff` | `#3451c7` | Links, info notices |
| `shadow-border` | `0 0 0 1px oklch(1 0 0 / 0.08)` | `0 0 0 1px oklch(0 0 0 / 0.08)` | Card and control ring |
| `shadow-border-hover` | `0 0 0 1px oklch(1 0 0 / 0.13)` | `0 0 0 1px oklch(0 0 0 / 0.14)` | Hover ring |
| `shadow-fr` | `none` | `none` | Ring on the main fill, set automatically only when a chosen fill is hard to see on the page (PRD-010) |

Measured contrast (WCAG, 2026-12-30):

| On | text | muted | faint | accent | ok | warn | danger | info |
|---|---|---|---|---|---|---|---|---|
| dark `ink` | 18.36 | 7.78 | 3.71 | 14.95 | 14.95 | 10.90 | 6.90 | 7.35 |
| dark `surface-2` | 15.19 | 6.99 | 3.60 | 12.37 | 12.37 | 9.02 | 5.71 | 6.08 |
| light `ink` | 17.68 | 6.47 | 3.32 | 5.67 | 5.85 | 4.93 | 5.04 | 6.16 |
| light `surface` | 19.16 | 6.69 | 3.36 | 6.14 | 6.34 | 5.34 | 5.46 | 6.67 |
| light `surface-2` | 16.46 | 6.31 | 3.26 | 5.28 | 5.44 | 4.58 | 4.69 | 5.73 |

`on-fr` on `fr`: 14.95 in both themes. Main fill vs page: dark 14.95, light 17.68 (it was 1.18 with lime in light, which is why light switched to black + lime).

Rules:
- Body text contrast at least **4.5:1**, large text and icons at least **3:1**. All pairs above on `ink`/`surface` pass; `text-faint` is only for non-essential text.
- **Never rely on colour alone.** Status always has a word or icon too: "active", "expires in 3 days", "expired 5 days ago".
- The lime is an accent. At most one lime primary button per screen.
- **`fr` is for fills, `accent` for text.** Lime text on white is unreadable (1.18:1), so anything lime that is read (a link, the active nav item, a focus ring) uses `accent`; `fr` only fills shapes that carry `on-fr` text.
- **Native controls follow the theme** through `color-scheme` on `<html>`; never hard-code `[color-scheme:dark]` on an input.
- **QR codes are always black on white**, in both themes (scanners expect dark on light).

## 3. Typography

From the ui-ux-pro-max "Geometric Modern" pairing, self-hosted through `@fontsource-variable/*`.

| Role | Font (Tailwind) | Weights |
|---|---|---|
| Display / headings / wordmark / big numbers | **Outfit** (`font-display`) | 600, 800 |
| Body / UI | **Work Sans** (`font-sans`, default) | 400, 500, 600 |
| Fallback | `system-ui, -apple-system, "Segoe UI", sans-serif` | |

| Style | Size / line height | Use |
|---|---|---|
| Display | 40 / 44, Outfit 800, tracking -0.02em | Wordmark, member "days left" number |
| H1 | 28 / 34, Outfit 600 | Page titles |
| H2 | 20 / 28, Outfit 600 | Section titles, card titles |
| Body | 16 / 24, Work Sans 400 | Default text (**never below 16px on inputs**, which stops iOS zooming in) |
| Small | 14 / 20 | Table cells, secondary text, list meta |
| XS | 12 / 16 | Badges, timestamps only |
| Stat | 24–40, Outfit 600, `tabular-nums` | Dashboard counters, money, days left |

- **All money, counts and dates in tables use `tabular-nums`** so columns line up.
- Wordmark: lowercase `spotr` in `text`, followed by a lime `.` in `fr`. Never capitalised.
- UI copy is sentence case or lowercase. Never ALL CAPS except tiny table headers.

## 4. Spacing, layout, radius

- 4px base scale: `4 · 8 · 12 · 16 · 24 · 32 · 48 · 64`. Screen padding 16px on mobile, 24px from `md`.
- **Owner dashboard:** bottom nav (max 5 items) below 1024px, left sidebar (240px) from 1024px. Content max width `80rem`.
- **Use the width (better-layout, 2026-12-30).** Owner pages fill the content area (up to `80rem`); a page never caps itself narrower and leaves the rest empty.
  - **Short cards share a row while they fit:** grids use `repeat(auto-fill, minmax(<card min>, 1fr))` (stat cards 10rem, list cards 18rem), so they collapse only when a card would get too narrow, not at a device size.
  - **Detail and settings pages** split from `xl` (1280px) into a main column (what people came for, left) and a side column (details, settings, secondary actions, right). Below that, one column in the same order: the DOM order is the reading order.
  - **Forms stay narrow** (`28rem`, about 30 characters per field) inside whatever column they sit in. Wide inputs are harder to scan.
  - **Lists keep the number at the trailing edge** of every row, however wide the row.
- **Member pages:** single column, max width `28rem`, centred.
- **Touch targets at least 44×44px**, with at least 8px between them. Table rows at least 48px tall on touch screens.
- Radius tokens: `rounded-sm 8px` (inputs, badges), `rounded-md 12px` (buttons, list rows), `rounded-lg 16px` (cards), `rounded-xl 24px` (sheets, modals), `rounded-full` (avatars, pills).
- **Nested radius:** outer radius = inner radius + padding (better-ui). A 12px button inside a card with 8px padding sits in a 20px card. Past 24px padding, treat them as separate surfaces.

## 5. Surfaces and elevation (better-ui values)

- Depth shadows disappear on dark backgrounds, so cards use **one white ring** instead of borders:
  - `shadow-border`: `0 0 0 1px oklch(1 0 0 / 0.08)`
  - `shadow-border-hover`: `0 0 0 1px oklch(1 0 0 / 0.13)`
- Keep `border: 1px solid transparent` under a shadow ring so forced-colours mode still draws an edge.
- Real borders stay on: dividers, table rows, form inputs (need 3:1 contrast), selected states.
- Content images (gym photos, member photos): `outline: 1px solid oklch(1 0 0 / 0.1); outline-offset: -1px`. Not on logos or illustrations.
- Scrollable sheets, dialogs and menus: `overscroll-behavior: contain`.

## 6. Icons

- Library: **Lucide** (`lucide-react`, added with the first feature that needs icons). One library only.
- **No emoji as UI icons.** Emoji are fine inside copy and WhatsApp messages.
- Icons use `currentColor`. States come from colour and opacity, not separate files. Outline by default, filled for the active nav item.
- Stroke follows adjacent text weight, using `absoluteStrokeWidth`: `1.5px` next to 400 text, `2px` next to 500–600, `2.5px` next to 700.
- Inline icons are 1em–1.25em of the text beside them. Standalone icon buttons use a 20px icon inside a 44px target.
- Icon-only buttons always have an `aria-label`.
- Optical alignment: a button with a leading icon has 2px less padding on the icon side (e.g. `ps-3.5 pe-4`).

## 7. Imagery and backgrounds

- Background is flat `ink`. No gradients behind content, no stock photos in the product UI.
- Allowed decoration: a soft lime glow (`radial-gradient` of `fr` at 8–12% opacity) behind empty states and the member check-in success screen only.
- Avatars: member photo if uploaded, otherwise initials on a tinted circle generated from the member id.
- Public gym page: the gym's own photos (WebP/AVIF, lazy-loaded, width and height set so nothing jumps, CLS < 0.1).
- Empty states: one short, friendly line plus one action, e.g. "no members yet. add your first one."

## 8. Motion

- Durations: micro 120ms (press, toggle), standard 200ms (sheets, tabs), large 300ms (page/modal). Exits are faster than enters.
- Easing: `--ease-enter: cubic-bezier(0.2, 0, 0, 1)`, `--ease-exit: cubic-bezier(0.4, 0, 1, 1)`.
- Animate `transform` and `opacity` only, never width/height/top.
- Every animation respects `prefers-reduced-motion: reduce` (the base CSS already shortens all motion).
- Check-in success: a 300ms scale-and-fade check on the lime glow. No confetti library.

## 9. Interaction and accessibility

- Visible focus ring on everything focusable: `outline: 2px solid var(--color-fr); outline-offset: 2px` (set globally in `index.css`). Never remove focus outlines.
- Hover styles only on hover-capable pointers (Tailwind 4's `hover:` already does this). Set `-webkit-tap-highlight-color: transparent` where a control draws its own pressed state.
- Every action that takes time shows feedback within 100ms: button spinner or skeleton, never a frozen screen.
- Forms: visible label above every input (no placeholder-only labels), error text right under the field, helper text for money ("in ₹") and phone ("+91").
- Destructive actions (archive member, delete plan) ask for confirmation and use `danger`.
- Every screen has a URL (deep links), and back goes where the user expects.
- Tables collapse to stacked cards below 768px.

## 10. Voice and copy

- Lowercase, short, friendly, gym-buddy tone. Never shaming members about money.
- Tagline: "your gym, spotted."
- Examples:
  - Owner home: "12 expiring this week" · "₹18,400 collected this month"
  - Member page: "23 days left" · "renew now" · "you're checked in ✓"
  - Reminder (WhatsApp text): "hey rahul, your monthly plan at iron house ends on 14 feb. renew here: <link>"
  - Empty: "no check-ins yet today."
  - Error: "that didn't go through. try again?"
- Money shows the ₹ symbol with Indian digit grouping and decimals only when needed: "₹1,200", "₹1,00,000", "₹350.50".
- Dates read like people talk: "today", "tomorrow", "in 3 days", then "14 feb" (lowercase month).

## 11. Tailwind mapping

Tokens live in `spotr-web/src/index.css` under `@theme`: `--color-*`, `--font-display`, `--font-sans`, `--radius-*`, `--shadow-border*`, `--ease-*`. Components use the generated classes (`bg-surface`, `text-danger`, `text-accent`, `rounded-lg`, `font-display`, `shadow-border`). Light values override the same variables under `:root[data-theme="light"]`, so no component needs a `dark:` or `light:` variant. **No raw hex values in components.**
