# PRD-007: Public gym page and trials

| | |
|---|---|
| **Status** | Built, waiting for user review (non-stop delegation, see §9) |
| **Area** | both (api + web) |
| **Created** | 2026-12-29 |
| **Depends on** | PRD-001 (gym, slug, timings), PRD-002 (plans, members) |

## 1. Problem
A gym has no simple web page to share on Instagram or WhatsApp. People who want to try the gym call or walk in, and the owner loses track of who asked for a trial and whether they ever joined.

## 2. Goal
Every gym has a page at `spotr.in/g/<slug>` with its plans, timings and contact. A visitor can ask for a free trial in a few seconds. The owner sees every request, calls or WhatsApps the person, marks how it went, and turns a "yes" into a member in two taps.

## 3. Scope
**In:**
- Public page `/g/<slug>`: name, area/city/address, call and WhatsApp buttons, timings with "open now / closed now", current plans with price and duration, free-trial form.
- Free-trial request: name, phone, preferred day (today to 14 days ahead), optional note.
- Spam guards: hidden honeypot field; at most 3 requests per phone per gym per day; at most 10 requests per IP per day (all gyms).
- Owner "trials" list under more: newest first, filter open (new + contacted) / joined / lost / all; call, WhatsApp, change status, "add as member".
- "add as member" opens the add-member form with name and phone filled in; once added, the request is marked joined.
- Dashboard: "N new trial requests" card; the public link becomes a real link (the "page coming soon" tag goes).

**Out (not in this PRD):**
- Photos (needs file storage; THEME.md already describes how they'll look when added).
- Notifying the owner by SMS/WhatsApp/email about a new request.
- Online booking of time slots, payments on the public page, reviews, search-engine pre-rendering.
- Trainers seeing trial requests.

## 4. User stories
- As a visitor, I want to see a gym's plans, prices and timings without signing up, so that I can decide whether to try it.
- As a visitor, I want to ask for a free trial with just my name and phone, so that the gym calls me.
- As an owner, I want a list of trial requests with one-tap call/WhatsApp, so that no lead is forgotten.
- As an owner, I want to turn a trial request into a member without retyping, so that joining is quick.

## 5. Requirements
1. `GET /api/public/gyms/{slug}` returns name, slug, address fields, contact phone, opening hours, and the gym's non-archived plans (name, duration, price), sorted by price. It never returns the UPI ID, check-in code or any member data. Unknown slug → 404.
2. `POST /api/public/gyms/{slug}/trials` with `{name, phone, preferredDate, note?, website?}`:
   - name 2–50 chars; phone a valid Indian mobile; preferredDate from the gym's today to today + 14; note ≤ 200 chars.
   - `website` is the honeypot: when it's filled in, reply 201 as if saved, but save nothing.
   - The same phone already asked this gym 3 times today (gym's day) → 429 "you've already asked today. the gym will call you soon."
   - This IP already sent 10 requests today (any gym) → 429 "too many requests from this network today. try calling the gym."
   - Saved with status NEW → 201.
3. Owner-only: `GET /api/app/leads?status=OPEN|NEW|CONTACTED|JOINED|LOST|ALL` (newest first, capped at 200), `PUT /api/app/leads/{id}/status` `{status}`, `GET /api/app/leads/summary` → `{newCount}`. Another gym's lead → 404.
4. Statuses: NEW → CONTACTED → JOINED or LOST; the owner may set any status at any time (mistakes happen).
5. "add as member" goes to `/app/members/new?name=…&phone=…&lead=<id>`; after the member is created the web marks the lead JOINED.

## 6. Acceptance criteria
- [ ] The public endpoint returns the gym and its current plans without signing in, never the UPI ID or check-in code; unknown slug → 404.
- [ ] A trial request is saved as NEW and shows in the owner's list; the honeypot saves nothing but still says 201.
- [ ] A 4th request from the same phone on the same day → 429; past dates and dates beyond 14 days → 400.
- [ ] Owner can change status; the open filter hides joined/lost; summary counts NEW.
- [ ] Trainers get 403 on leads; gym B can't see or change gym A's leads (404).
- [ ] Web: `/g/<slug>` renders at 375px and 1280px; the form shows a success state; the owner's trials list, status change and "add as member" prefill work.

## 7. UI notes
- **Public page** (`/g/<slug>`, no app nav, phone-first): gym name (display font), area · city, "open now" (ok colour) / "closed now"; call + WhatsApp buttons; "plans" list (name · duration, price right-aligned, tabular); "timings" (7 rows); "try it free" form; footer "made with spotr." small and muted (THEME: the gym leads, spotr stays in the footer). Page title = gym name.
- Form success: "done! {gym} will call you on +91 98765 43210 to fix a time." Error states inline under fields.
- **Owner trials** (more → trials, `/app/leads`): filter chips (open, joined, lost, all); rows "Asha · +91 98… · wants to come thu 2 jan · note", status select, call, WhatsApp ("hi Asha, this is {gym}. you asked for a free trial…"), "add as member" (hidden once joined). Empty: "no trial requests yet. share your page: {link}".
- Dashboard: "N new trial requests" card when N > 0 → `/app/leads`.

## 8. API and data notes
- New table `leads` (V8): `id`, `gym_id` FK, `name NVARCHAR(50)`, `phone NVARCHAR(16)` (E.164), `preferred_date DATE`, `note NVARCHAR(200) NULL`, `status NVARCHAR(10)` CHECK in (NEW, CONTACTED, JOINED, LOST), `created_at`, `updated_at`.
- Indexes: `(gym_id, created_at DESC)` for the list and the per-gym daily count; `(gym_id, phone, created_at)` for the per-phone daily count.
- New package `lead/` (named in ARCHITECTURE.md): `Lead`, `LeadStatus`, `LeadRepository`, `LeadService`, `LeadController` (owner), `PublicGymController` (public), `LeadDtos`.
- `GymRepository.findBySlug`, `GymService.publicPage(slug)`; plans via `PlanService.list(gymId, false)`.

---

## 9. Decision log (non-stop delegation)

The user said (2026-12-29): "build till prd 007 non stop but keep doig the entries and keep track of every decsion u make and why was that made also maintain the explain file for each change for each step". Every answer below is **Claude's decision (delegated)**, using ARCHITECTURE.md, THEME.md, karpathy-guidelines, ponytail and ui-ux-pro-max.

| # | Question | Decision | Why |
|---|---|---|---|
| Q1 | Where does the public page live? | `/g/<slug>`, the slug picked at setup (locked) | Already shown on the dashboard and in the setup form since PRD-001; changing it would break links owners shared |
| Q2 | What does the page show? | Name, address, call/WhatsApp, timings with open/closed now, current plans with prices | The three things a visitor asks before trying a gym: where, when, how much |
| Q3 | Photos? | Not now | Needs file storage, uploads and resizing: a PRD of its own. The page is useful without them |
| Q4 | Show the UPI ID publicly? | No | Nobody should pay before visiting; an exposed UPI ID invites fake "pay here" scams |
| Q5 | Trial form fields? | Name, phone, preferred day (≤ 14 days ahead), optional note | Phone is how gyms follow up; a day helps plan; anything more lowers sign-ups |
| Q6 | Spam protection without captcha or accounts? | Honeypot + 3 per phone per gym per day + **10 per IP per day** (changed after testing, user: "Yes, add them"; was 50 per gym per day, which let one person switch a gym's form off), counted in the database | No new dependency or service; DB counts survive restarts (same approach as OTP limits in PRD-004). Honeypot pretends success so bots don't learn |
| Q7 | Verify the phone by OTP? | No | Costs an SMS per request and adds friction; a fake number only wastes one call |
| Q8 | What if the phone is already a member? | Accept it like any request | Could be a lapsed member coming back; the owner decides. Telling the public "already a member" would leak who's a member |
| Q9 | Lead statuses? | NEW, CONTACTED, JOINED, LOST; any change allowed | Matches how owners think; free changes because mis-taps happen and there's no money involved |
| Q10 | How does a lead become a member? | Prefilled add-member form; the web marks the lead JOINED after the member is created | Reuses the existing add-member screen and API unchanged; no new coupling between members and leads |
| Q11 | Who sees leads? | Owner only | Leads are sales data; trainers have no use for them in the MVP (PRD-006 Q6 keeps trainers away from money and setup) |
| Q12 | Notify the owner of new requests? | Dashboard card only | No SMS/WhatsApp provider yet (PRD-004 uses a dev sender); the dashboard is opened daily |
| Q13 | List size? | Newest 200 with a status filter, no paging | A neighbourhood gym gets a handful per week; paging is code nobody needs yet |
| Q14 | Search engines? | Plain SPA page with the gym name as title | Pre-rendering needs a server-rendering setup; sharing links on WhatsApp/Instagram works without it |
| Q15 | Endpoint names | `/api/public/gyms/{slug}` and `/trials`; owner side `/api/app/leads` | ARCHITECTURE.md route groups; "lead" is the glossary word, "trial" is what visitors see |

**Open questions:** none.

---

## 10. Build plan
Written 2026-12-29. **Approved under the non-stop delegation** (quote in §9).

**Reuses:** `gyms.slug`, `GymService` (+ `publicPage`), `OpeningHours`, `PlanService.list`, `PhoneNumbers`, `TimeConfig.gymToday`, `JwtService.requireOwner/requireGymId`, `ApiException`, `/api/public/**` permitAll (PRD-006); web `api()`, `TextField`, `Button`, `SelectField`, `whatsappLink`, `formatRupees`, `formatDate`, `isIndianMobile`, `MemberNewPage`, `DAY_NAMES`.
**New:** V8 `leads`; `lead/` (`Lead`, `LeadStatus`, `LeadRepository`, `LeadService`, `LeadController`, `PublicGymController`, `LeadDtos`); `ApiException.tooMany`; web `features/public-page/` (`PublicGymPage`, `api.ts`), `features/leads/` (`LeadsPage`, `api.ts`), dashboard card, prefill in `MemberNewPage`.

1. V8 migration → verify: applies; context test passes.
2. Public page + trial endpoint with guards → verify: flow tests (fields, 404, honeypot, 429s, dates).
3. Owner leads list/status/summary → verify: flow tests incl. trainer 403 and tenancy.
4. Web: public page, trials list, dashboard card, prefill → verify: build, lint, tests, browser at 375 and 1280.
5. EXPLAIN.md (backend in depth), SYSTEM_DESIGN.md, build notes.

**Skipped:** §3 Out.

## 11. Build notes
Built 2026-12-29 under the non-stop delegation. **Status: built, waiting for user review.**

**What ran and passed**
- Backend: `mvnw test`: **74 tests, 0 failures** (3 new in `LeadFlowTest`: public page fields and hidden UPI/check-in code, trial guards (honeypot, dates, 3/phone, 50/gym, 404), owner statuses + trainer 403 + tenancy). V8 applied.
- Web: build and lint clean; **22 tests** pass (5 new).
- Browser (throwaway gym, deleted afterwards): public page at 375px and 1280px, "closed now" correct for the time, form errors then success; owner list, "add as member" prefilled → member created → request JOINED; dashboard "1 new trial request"; your own dashboard now links to `/g/neros-gym`.

**Changes from the plan (and why)**
- One `LeadController` for both the public and the owner endpoints instead of a separate `PublicGymController`: they share one service and the file stays short.
- No `ApiException.tooMany`: the existing `new ApiException(TOO_MANY_REQUESTS, …)` pattern from PRD-004 is used, so the API isn't changed for two call sites.
- Added (not in the plan): `lib/api.readBody`, because `api()` would have crashed on the trial endpoint's empty 201. Moved `dayKeyOf`/`hoursText` into `gym/openingHours.ts` so three screens share them.

**Not verified**
- Real phones tapping call/WhatsApp links (the links are built by the tested `whatsappLink`).
- How the page looks when shared on WhatsApp/Instagram (no link preview tags; Q14 keeps pre-rendering out).
- Your own public page (`/g/neros-gym`) was not opened, so nothing was added to your gym.

**Per-IP limit (2026-12-29, user: "Yes, add them"):** V9 adds `leads.request_ip`; the 50-per-gym cap is gone and each IP may send 10 requests a day across all gyms (Q6). Test: after 10 from one IP the 11th is refused, while another IP still gets through. Known limit: a flood from many IPs fills the owner's list (newest 200 shown) but never switches the form off.
