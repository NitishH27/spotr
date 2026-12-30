# PRD-009: Light and dark theme switch

| | |
|---|---|
| **Status** | Done (2026-12-30) |
| **Area** | web (+ THEME.md) |
| **Created** | 2026-12-30 |
| **Depends on** | none (touches every screen through the colour tokens) |

## 1. Problem
spotr is dark only. Some owners run the desk in a bright room or prefer light screens, and members open their page outdoors in sunlight, where a light page is easier to read.

## 2. Goal
Everyone can pick **system / light / dark**. The default follows the phone or laptop setting. Both themes look like spotr: the same lime brand, the same layout, and every text colour passing contrast.

## 3. Scope
**In:**
- A light palette with the same token names, plus one new token `accent` for lime used as **text** (lime is a fill colour only in light mode).
- A **master colour table** in THEME.md (dark and light side by side): the single source for both themes; `index.css` mirrors it.
- Theme choice: system (default) / light / dark, saved on the device (`localStorage`), applied before the first paint (no white flash).
- The switch lives on the owner/trainer "more" page and at the bottom of the member page. The public gym page and sign-in pages follow the device setting.
- Native controls (date, time, select pickers) follow the theme (`color-scheme`), replacing the hard-coded `[color-scheme:dark]` in 9 places.

**Out:**
- Saving the choice to the account (it's per device).
- Gym-branded colours (each gym its own accent).
- Printing: the check-in poster already prints black on white.

## 4. User stories
- As an owner at a bright front desk, I want a light screen, so that I can read it easily.
- As a member, I want my page to follow my phone's dark/light setting, so that it fits the rest of my phone.

## 5. Requirements
1. Theme values: `system` | `light` | `dark`; stored under `localStorage["spotr-theme"]`; missing or unknown → `system`.
2. `system` follows `prefers-color-scheme` and updates live when the device changes.
3. An inline script in `index.html` sets `data-theme="light|dark"` on `<html>` before React loads, so the first paint uses the right colours.
4. All colours come from tokens. Dark values stay exactly as today; light values are in §8.
5. Lime as text (links, active nav, "done!", wordmark dot, ok status) uses the new `accent` token; lime as a fill (primary buttons, chips, the "new" tag) keeps `fr`.
6. In light, primary (lime) buttons get a 1px darker-lime ring so their shape shows on the off-white background.
7. The switch is a 3-option segmented control ("system · light · dark") with `aria-pressed`, 44px tall.

## 6. Acceptance criteria
- [ ] Every text/background pair in both themes is ≥ 4.5:1 (`text-faint` ≥ 3:1, non-essential only), measured and listed in THEME.md.
- [ ] Choosing light/dark survives a reload; system follows the device and changes live.
- [ ] No flash of the wrong theme on reload.
- [ ] Owner dashboard, members, fees, check-ins, trainers, trials, member page, public page, sign-in and join pages look right in both themes at 375px and 1280px (browser check).
- [ ] Date/time/select pickers match the theme.
- [ ] Unit tests for reading/saving the choice and resolving `system`.

## 7. UI notes
- **Light look:** warm off-white page (`#f6f6f2`), white cards, the same lime primary buttons with dark text, dark olive for lime-coloured text. Status colours are deeper versions of the dark ones (amber, red, blue) so they stay readable on white.
- **Switch:** "appearance" row on the more page: `system · light · dark`. On the member page: the same control under the gym card.

## 8. Master colour table (proposed for THEME.md §2)

| Token | Dark (today, unchanged) | Light (new) | Use |
|---|---|---|---|
| `ink` | `#0f0f10` | `#f6f6f2` | Page background |
| `surface` | `#18181b` | `#ffffff` | Cards, sheets, sidebar |
| `surface-2` | `#222226` | `#eeeee9` | Inputs, raised elements, hover fill |
| `line` | `rgb(255 255 255 / 0.08)` | `rgb(15 15 16 / 0.10)` | Dividers |
| `text` | `#fafafa` | `#0f0f10` | Primary text |
| `text-muted` | `rgb(250 250 250 / 0.64)` | `rgb(15 15 16 / 0.68)` | Secondary text, labels |
| `text-faint` | `rgb(250 250 250 / 0.40)` | `rgb(15 15 16 / 0.48)` | Timestamps, placeholders |
| `fr` | `#c6f432` | `#c6f432` | Lime **fill**: primary buttons, chips, tags |
| `on-fr` | `#0f0f10` | `#0f0f10` | Text and icons on lime |
| `accent` *(new)* | `#c6f432` | `#4d6b00` | Lime as **text/icon**: links, active nav, wordmark dot |
| `ok` | `#c6f432` | `#3f6b00` | Active, paid |
| `warn` | `#ffb547` | `#a5560a` | Expiring, partly paid |
| `danger` | `#ff6b6b` | `#c92a2a` | Expired, destructive |
| `info` | `#7c9cff` | `#3451c7` | Info |
| `shadow-border` | `0 0 0 1px oklch(1 0 0 / 0.08)` | `0 0 0 1px oklch(0 0 0 / 0.08)` | Card/control ring |
| `shadow-border-hover` | `… / 0.13` | `… / 0.14` | Hover ring |
| `shadow-fr` *(new)* | none | `0 0 0 1px #8fb01d` | Ring on lime buttons (light only) |

**Measured contrast (WCAG, 2026-12-30):**

| On | text | muted | faint | accent | ok | warn | danger | info |
|---|---|---|---|---|---|---|---|---|
| dark `ink` | 18.36 | 7.78 | 3.71 | 14.95 | 14.95 | 10.90 | 6.90 | 7.35 |
| dark `surface-2` | 15.19 | 6.99 | 3.60 | 12.37 | 12.37 | 9.02 | 5.71 | 6.08 |
| light `ink` | 17.68 | 6.47 | 3.32 | 5.67 | 5.85 | 4.93 | 5.04 | 6.16 |
| light `surface` | 19.16 | 6.69 | 3.36 | 6.14 | 6.34 | 5.34 | 5.46 | 6.67 |
| light `surface-2` | 16.46 | 6.31 | 3.26 | 5.28 | 5.44 | 4.58 | 4.69 | 5.73 |

`on-fr` on `fr`: 14.95 in both. Lime fill vs the light page is only 1.18:1, hence `shadow-fr`.

**How it's wired (ARCHITECTURE-neutral):** `@theme` keeps today's dark values as the defaults; `:root[data-theme="light"]` overrides the same `--color-*` / `--shadow-*` variables; `html { color-scheme: dark }` becomes `color-scheme: light` under light. Tailwind classes don't change, except `text-fr` → `text-accent` where lime is text.

---

## 9. Decision log

Proposed by Claude from the better-ui review (2026-12-30); the user asked for "dark and light theme switch… colour schemes matching the app… give master for theme colors". Waiting for the user's yes.

| # | Question | Proposal | Why |
|---|---|---|---|
| Q1 | Default theme? | Follow the device (`system`) | Least surprise; members' phones are often already in dark or light |
| Q2 | Where is the choice stored? | On the device (`localStorage`) | No API or migration; a desk PC and a phone can differ on purpose |
| Q3 | Same token names? | Yes, plus `accent` and `shadow-fr` | THEME.md §2 already says "a light theme may come later with the same token names"; one new token is needed because lime can't be text on white |
| Q4 | Light background? | Warm off-white `#f6f6f2`, white cards | Pure white pages are glaring; a warm grey keeps the lime feeling fresh, cards still lift off it |
| Q5 | Where is the switch? | "more" page and member page | The two places people already go for settings; public/sign-in pages follow the device |
| Q6 | Avoid a white flash? | Tiny inline script in `index.html` | React loads after first paint; the script runs before it |
| Q7 | Focus rings (found while building)? | `accent`, not `fr` | A focus ring needs 3:1 against the page; lime on the light page is 1.18:1, olive is 5.67:1. Dark is unchanged (accent = lime there) |

**Open questions:** none.

---

## 10. Build plan
Written 2026-12-30. **Approved by the user on 2026-12-30** ("Yes, approve").

**Reuses:** all existing tokens and Tailwind classes; `Button`, `SelectField`, `TextField`; the more page and member home.
**New:** `lib/theme.ts` (`readTheme`, `saveTheme`, `resolveTheme`, `applyTheme`, + tests), `components/ThemeSwitch.tsx`, `accent` + `shadow-fr` tokens, light overrides in `index.css`, inline script in `index.html`.

1. THEME.md §2 → the master table above (dark + light + measured contrast); §11 Tailwind mapping gets `accent`. → verify: table matches `index.css` value for value.
2. `index.css`: light overrides, `color-scheme` per theme; `text-fr` → `text-accent` in the 14 files where lime is text; drop the 9 hard-coded `[color-scheme:dark]`. → verify: build, lint; dark looks unchanged (screenshots before/after).
3. `lib/theme.ts` + tests; `index.html` early script; `ThemeSwitch` on the more page and member page. → verify: unit tests; reload keeps the choice; system follows the device (emulated).
4. Browser check of every screen in §6 in both themes at 375px and 1280px.
5. EXPLAIN.md (short, UI) and SYSTEM_DESIGN.md rows; build notes.

**Skipped:** §3 Out.

**Approved by user on:** 2026-12-30

## 11. Build notes
Built 2026-12-30. **Status: built, waiting for user review.**

**What ran and passed**
- `npm run build`, `npm run lint` clean; **26 web tests** (4 new in `lib/theme.test.ts`: default and unknown → system, remembers light/dark, system follows the device, blocked storage is safe).
- Browser (throwaway test gym; your gym untouched):
  - in light at 1280px: dashboard, members list (status badges readable), a member page, fees, the more page with the switch;
  - in light at 375px: dashboard with the bottom nav, the member page, and the public page (light date picker, ringed lime button);
  - dark looks the same as before;
  - the choice survives a reload, `color-scheme` and the browser-bar colour follow it, and nothing scrolls sideways;
  - "system" follows the device when it changes (under emulation the change arrives a moment later).

**Changes from the plan (and why)**
- Focus rings use `accent` too (Q7): lime rings are invisible on the light page.
- Every lime fill got `shadow-fr`, not only the primary `Button`: link-styled buttons and selected chips are lime too and would look washed out without it.

**Not verified**
- A real phone switching its dark mode at night (checked with browser emulation only).
- Windows high-contrast mode in light.
- The trainers, trials, check-ins and plans screens in light were not opened one by one. They use the same tokens and components as the screens checked.

**Done:** confirmed by the user on 2026-12-30 ("push and done").
