# PRD-010: Choosable brand colours

| | |
|---|---|
| **Status** | Done (2026-12-30) |
| **Area** | both (api + web) |
| **Created** | 2026-12-30 |
| **Depends on** | PRD-009 (light/dark theme, token system) |

## 1. Problem
In the light theme the lime primary colour blends into the page and into the grey secondary buttons (lime vs page 1.18:1, lime vs secondary 1.10:1, secondary vs page 1.07:1; measured 2026-12-30). Lime only works on dark. Gyms also have their **own existing brand colours** that spotr should match (user, 2026-12-30). The user also wants the main and primary colours to be choosable and saved in the database, so the colour scheme follows the person or gym.

## 2. Goal
spotr wears each gym's own brand colours: the owner sets them once, and owner, trainers, members and the public gym page all see them. Anyone can still pick personal colours that apply only for them (Q1a).

## 3. Scope
**In:**
- **Gym brand colours** (owner, in gym settings): a main colour and an accent colour, separately for light and for dark (Q1a, Q6, Q7).
- **Personal colours** (anyone: owner, trainer, member) with the same four picks, applying only to that person (Q1a, Q4).
- A **free colour picker** (Q2) that, after a pick, **suggests 3–4 matching combinations** (main + accent) that read well in that theme (Q3).
- An **automatic readability fix** (Q3a): the main colour fills buttons exactly as picked; the text on it is black or white, whichever reads better; wherever the main or accent colour is used as text, it is darkened or lightened (same hue) until it reaches 4.5:1 on that theme's background.
- **New default** (Q5): black + lime. Dark: lime buttons, black text (unchanged). Light: near-black buttons with lime text, olive links.
- The colours apply everywhere the person is signed in, on any device (saved in the database). The public gym page uses the gym's colours.

**Out:**
- Backgrounds, cards, text and status colours (green/amber/red) stay the theme's (Q6).
- Logos, fonts and images (gym logo upload is a separate PRD).
- Colours on sign-in, sign-up and join pages, where nobody is known yet: they show the default.

## 4. User stories
- As a gym owner, I want spotr in my gym's brand colours, so that my members feel it's our gym's app.
- As a visitor, I want the gym's public page in its brand colours, so that it looks like the gym I know.
- As a member or trainer, I want to pick my own colours, so that the app looks the way I like.

## 5. Requirements
1. Four colour slots per level: light main, light accent, dark main, dark accent. Each is a `#rrggbb` value or empty.
2. **Which colours a person sees, per theme:**
   1. if they have **any personal colour**: their slot for this theme, else their slot for the other theme (Q8, Q9);
   2. otherwise **the gym's**: its slot for this theme, else its slot for the other theme (Q8 at gym level, Q1a);
   3. otherwise **the default** (Q5).

   An empty accent with a set main uses the main colour for text, after the readability fix.
3. **Readability fix (Q3a, Q10):** text on the main colour is **the accent**, shaded (same hue) until it reads at 4.5:1 on that fill; if no shade can, or no accent is set, `#0f0f10` or `#ffffff`, whichever has the higher contrast. spotr's default keeps its own pairs (black on lime, lime on black). Main or accent used as text is moved in lightness (same hue) until it reaches 4.5:1 on the theme background. Button fills use the exact picked colour.
4. **Suggestions (Q3):** for a picked main colour, 3–4 accents chosen from colour harmony (complementary, split-complementary, analogous, plus a neutral partner such as lime for black), each already passing the readability rule in that theme.
5. Light main colours get a ring when the fill is hard to see on the page (as `shadow-fr` does today).
6. "Use gym colours" (personal) and "reset to default" (gym) clear the colours.

## 6. Acceptance criteria
- [ ] Owner sets gym colours → owner, trainers, members and the public page show them in the matching theme.
- [ ] A person with personal colours sees theirs in both themes; without, they see the gym's; without either, black + lime.
- [ ] Any picked colour, including pale yellow, black and navy, leaves every text pair at 4.5:1 or more (unit-tested over a spread of colours).
- [ ] Suggestions pass the same check.
- [ ] Only the owner can change gym colours; people change only their own; gym B can't touch gym A (404).
- [ ] Invalid colour values → 400.

## 7. UI notes
- **Gym colours:** gym settings → "brand colours": light/dark tabs; main and accent swatches with a picker; a "suggested combinations" row; a live preview (button, chip, link, nav item) for that theme; "reset to default".
- **Personal colours:** next to "appearance" on the more page and the member page: the same picker, with "use gym colours" instead of reset.

## 8. API and data notes
- V10: four nullable `CHAR(7)` colour columns (CHECK `#[0-9a-f]{6}`) on `gyms` (brand), `staff` and `members` (personal).
- `PUT /api/app/gym/colours` (owner), `PUT /api/app/me/colours` (staff, personal), `PUT /api/me/colours` (member, personal).
- The colours ride along on existing responses: `/api/app/me` (gym + personal), `/api/me` (gym + personal), `/api/public/gyms/{slug}` (gym).
- The web works out the final colours in one helper (`lib/colours.ts`, unit-tested) and sets the CSS variables (`--color-fr`, `--color-on-fr`, `--color-accent`, `--shadow-fr`) for the current theme.

---

## 9. Grill log

Grilled one question at a time (the user's preference). Answers in the user's words.

| # | Question | Answer (user's words) | Changed |
|---|---|---|---|
| Q1 | Who picks the colour: the gym owner for the whole gym, or each user? (Claude recommended per gym) | "Each user" | §2, §8: the colour is saved per account; each person sees their own pick |
| Q2 | Ready-made palettes or a free colour picker? (Claude recommended palettes) | "Free colour picker" | §3, §5: any colour; the app works out matching shades |
| Q3 | When a pick is hard to read: auto-adjust the shades, or warn and save as-is? (Claude recommended auto-adjust) | "we can maybe suggest shades that match the selected color for example if black is selected then we can suggest ccolor combination that goes well ?" | §5, §7: after a pick, the app suggests matching colour combinations. Follow-up Q3a asks whether auto-adjust stays as a safety net |
| Q3a | Suggest combinations, and still auto-fix any choice that's unreadable? (Claude recommended both) | "Suggest + auto-fix" | §5: suggested combinations are readable in both themes; a kept colour stays exact as a button fill, and is only darkened or lightened where it's used as text, until it reaches 4.5:1 |
| Q4 | Can members pick their own colour too, or only owners and trainers? (Claude recommended members too) | "Members too" | §3, §8: saved on both staff and member accounts; the picker is on the more page and the member page |
| Q5 | Default look before anyone picks (also sign-in, join and public pages): black + lime, or keep lime buttons? (Claude recommended black + lime) | "Yes, black + lime" | §5, THEME.md: dark unchanged (lime buttons, black text); light = near-black buttons with lime text (14.95:1), olive links |
| Q6 | Does a person pick button + accent colours only, or the background too? (Claude recommended button + accent only) | "Button + accent only" | §3, §8: two colours saved per person (main = buttons, selected chips, active nav; accent = links, highlights, wordmark dot); backgrounds, cards, text and status colours stay the theme's |
| Q7 | One pick for both light and dark, or a separate pick for each? (Claude recommended one pick) | "Separate per theme" | §5, §8: four colours per person (light main + accent, dark main + accent); the picker has a light tab and a dark tab |
| Q8 | If someone sets only one theme, show the default black + lime in the other, or reuse their pick? (Claude recommended the default) | "Reuse their pick" | §5: an unset theme reuses the other theme's colours, with the readability auto-fix (Q3a) |
| — | (User, unprompted, after Q8) | "we are adding this as the brand can have their own color scheme exisitng so we need to match to it" | §1, §2: the purpose is matching a gym's **existing brand colours**. This may change Q1 (per user vs per gym), so Q1a re-asks it |
| Q1a | Now that the goal is matching the gym's brand, who sets the colours: gym brand with personal overrides, gym brand only, or per person? (Claude recommended gym brand with overrides) | "Gym brand + overrides" | §2, §3, §8: replaces Q1. The owner sets the gym's colours (button + accent, light and dark), seen by owner, trainers, members and the public page; anyone can set personal colours that apply only for them. Q2–Q8 apply at both levels |
| Q9 | When personal and gym colours are set for different themes, which wins? (Claude recommended personal) | "Personal wins" | §5: anyone with personal colours sees them in both themes (reusing per Q8); the gym's colours apply only to people with no personal choice; a "use gym colours" button drops the override |
| Q10 | (After building, the user asked which colour goes where, then:) "lets make button text also of the accent color". Rules proposed by Claude: accent on the button is shaded until it reads at 4.5:1 on that fill, else black/white; no accent → black/white as before; spotr's default unchanged | "Yes, go ahead" | §5.3: text on the main fill is the accent (made readable on the fill). Picker labels corrected: the active menu item was always the accent, not the main colour |
| Q11 | (User screenshot: white accent on #ff0000 showed dark button text and looked broken. White on #ff0000 is 4.0:1, under the 4.5 rule.) Show a hint with a one-tap fix, or allow 3:1 for button text? (Claude recommended the hint) | "Hint + one-tap fix" | §5.3, §7: when the accent can't be used as picked on buttons, the picker says so, shows what buttons use instead, and offers a main colour a touch lighter or darker that keeps the accent exactly |

**Open questions:** none.

---

## 10. Build plan
Written 2026-12-30. **Approved by the user on 2026-12-30** ("Yes, approve").

**Reuses (in SYSTEM_DESIGN.md):**
- Tables and entities: `gyms`/`Gym`, `staff`/`Staff`, `members`/`Member`.
- Endpoints and services: `MeController` (`/api/app/me`), `MemberHomeController` (`/api/me`), `LeadService.publicPage` + `PublicGym`, `GymService`, `JwtService.requireOwner/requireGymId`, `ApiException`.
- Web: `lib/theme.ts` (`applyTheme`), `ThemeSwitch` placement on the more and member pages, `GymSettingsPage`, the `index.css` tokens (`fr`, `on-fr`, `accent`, `shadow-fr`), `Button`.

**New (added to SYSTEM_DESIGN.md as planned):**
- API: V10 migration; `common/Colours` (record of 4 optional `#rrggbb` values + validation); `PUT /api/app/gym/colours`, `PUT /api/app/me/colours`, `PUT /api/me/colours`.
- Web: `lib/colours.ts` (contrast, readable shade, text-on-colour, suggestions, which colours win) + tests; `components/ColourSettings.tsx` (light/dark tabs, picker, suggestions, preview).

**Steps**
1. **Default black + lime in light:** THEME.md master table (light `fr` = `#0f0f10`, `on-fr` = `#c6f432`), then `index.css`.
   → verify: light buttons clearly stand out from the page and the grey buttons (measured); dark unchanged.
2. **V10 + backend:** colour columns with CHECK constraints; `Colours` record; the 3 PUT endpoints; colours added to `/api/app/me`, `/api/me` and the public gym page.
   → verify: flow tests: owner sets gym colours, trainer 403 on gym colours, everyone sets their own, bad hex → 400, gym B → 404, the public page shows gym colours.
3. **`lib/colours.ts`:** pure functions.
   → verify: unit tests over a spread of colours (white, black, pale yellow, navy, lime, red…) showing every text pair reaches 4.5:1, suggestions pass too, and the order personal → gym → default with theme reuse (Q8, Q9).
4. **Apply colours:** `applyTheme` also sets `--color-fr`, `--color-on-fr`, `--color-accent` and `--shadow-fr` from the resolved colours whenever the theme, the signed-in person or the colours change.
   → verify: browser: gym colours on owner, trainer, member and public pages; personal override; reset.
5. **`ColourSettings`:** in gym settings ("brand colours", owner) and beside "appearance" (personal, with "use gym colours").
   → verify: browser at 375px and 1280px in both themes.
6. **Docs:** EXPLAIN.md (backend in depth: migration, CHECK constraint, endpoints; web short), SYSTEM_DESIGN.md (planned → live), build notes.

**Skipped:** §3 Out.

**Approved by user on:** 2026-12-30

## 11. Build notes
Built 2026-12-30. **Status: built, waiting for user review.**

**What ran and passed**
- Backend: **84 tests** (4 new in `ColoursFlowTest`: gym colours seen by everyone and on the public page, owner-only; personal colours per staff/member; only `#rrggbb` accepted by the API and by the database CHECK; gym B never reaches gym A).
- Web: build and lint clean; **34 tests** (8 new in `lib/colours.test.ts`: 18 colours including black, white, pale yellow and navy, in both themes; every text pair ≥ 4.5:1; suggestions readable; personal → gym → default with theme reuse).
- Browser (throwaway gym, deleted; your gyms untouched, no colours set on them):
  - the light default (black buttons, lime text) now stands out;
  - gym red + suggested blue recolour the whole app at once, and the public page;
  - the dark tab reuses the light picks (blue lightened for dark);
  - a personal teal overrides the gym in light and dark;
  - "use gym colours" returns to red;
  - 375px fits.

**Changes from the plan (and why)**
- Columns are `NVARCHAR(7)`, not `CHAR(7)`: this project maps Java strings to NVARCHAR, so no special mapping is needed; the CHECK still allows only `#rrggbb`.
- One `Colours` record is both the stored value (`@Embeddable`) and the request/response body: it's a plain value with nothing secret, so a second copy would be duplication.
- The picker is in `components/` (shared by gym settings, the more page and the member page).
- Choosing a colour uses the phone's or browser's own colour picker (`<input type="color">`).

**Not verified**
- The native colour picker dialog itself on a real phone (the browser check set its value directly).
- The member side of the picker in the browser: your own member session (Satorou) was left untouched; the member endpoint is covered by `ColoursFlowTest`.

**Q10 change (2026-12-30): button text in the accent colour.** `lib/colours.ts` gained `accentOn(accent, fill)`, which `cssVars` now uses for `--color-on-fr`. A new test runs every main × accent pair from the 18-colour set in both themes (648 checks), and the button text always reads at 4.5:1 or better. In the browser, a navy main with the suggested amber accent shows amber button text, shaded lighter on navy, while page links keep the exact amber. The picker's help text now matches the code: main = "buttons, selected tabs and chips, switches, tags"; accent = "text on buttons, links, active menu item, highlights". 37 web tests pass.

**Q11 change (2026-12-30): hint + one-tap fix.** `lib/colours.fillFor(accent, main)` nudges the main colour lighter or darker in small steps (same hue; the smallest nudge wins) until the accent reads on it at 4.5:1 as picked. `ColourSettings` shows a hint whenever the button text differs from the picked accent ("#ffffff is hard to read on #ff0000, so buttons use #141414 text instead") with a "use #eb0000 for buttons" button. Tests cover the screenshot case (white on #ff0000 → #eb0000, still red, white kept exactly) and check every pair's fix. In the browser, one tap turned the preview button to #eb0000 with white text and the hint went away. 38 web tests pass.

**Done:** confirmed by the user on 2026-12-30 ("push and done").
