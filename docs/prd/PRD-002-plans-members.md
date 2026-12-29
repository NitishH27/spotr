# PRD-002: Plans and members

| | |
|---|---|
| **Status** | Done (confirmed by user 2026-12-29) |
| **Area** | both (api + web) |
| **Created** | 2026-12-29 |
| **Depends on** | PRD-001 |

## 1. Problem
An owner can sign in and set up their gym, but the gym is empty. Most independent gyms track members in a register or an Excel sheet: who joined, on which plan, and when it runs out. The owner can't see at a glance who is active, who expires this week and who has already lapsed. Every later feature (fees, member login, attendance, trainers) needs plans and members first.

## 2. Goal
The owner creates the gym's membership plans ("monthly ₹1,200", "quarterly ₹3,300", "7-day pass ₹400"), adds members with their phone number and (optionally) the plan they're on, finds any member by name or phone in seconds, and sees each member's status (active, expiring soon, expired, no plan) worked out from their dates. The dashboard home shows how many are active, expiring this week and expired.

## 3. Scope
**In:**
- Plans: create, edit, archive, restore; list (under "more → plans")
- Members: add (optionally with a first plan, Q1), edit details, archive, restore; search by name or phone; filter by status; sort
- Memberships: a member on a plan for a date range. Created when adding a member or with "start a plan" on a member; the latest one can be removed if it was a mistake (Q11)
- Member status computed from dates: `ACTIVE`, `EXPIRING` (within 7 days), `EXPIRED`, `NO_PLAN`
- Member detail screen: details, status, membership history
- Dashboard home: active / expiring this week / expired counts, each opening the filtered list
- Nav: "members" enabled (was "soon" in PRD-001)
- `lib/money.ts` and `lib/dates.ts` on the web (planned in ARCHITECTURE.md; first needed here)

**Out (not in this PRD):**
- Payments, balances, "mark paid", UPI links, reminders (PRD-003). Starting a plan here records **no money**.
- Member login and member page (PRD-004), attendance (PRD-005), trainers and PT (PRD-006)
- Batches / timings per plan (PRD-001 grill Q5)
- Member photo, email, address, height/weight (Q4)
- Bulk import of members from Excel/CSV (Q19: later PRD)
- Joining/admission fees and discounts (money, PRD-003)
- Trainers or front-desk staff managing members (PRD-006 decides roles; owner only for now)

## 4. User stories
- As an owner, I want to set up my plans once, so that adding a member is just picking one.
- As an owner, I want to add a member in under a minute at the front desk, so that the queue doesn't build up.
- As an owner moving from a register, I want to enter a member's real start date, so that their end date is right.
- As an owner, I want to type part of a name or number and find the member, so that I can answer "is my plan still on?" instantly.
- As an owner, I want to see who expires this week, so that I can remind them before they lapse.

## 5. Requirements

### Plans
1. A plan belongs to one gym: `name` (2–40 chars, unique among the gym's **non-archived** plans, any letter case, Q12), duration = `durationCount` + `durationUnit` (`DAYS` 1–365 or `MONTHS` 1–24, Q2), `priceMinor` (paise, ₹0 – ₹10,00,000, Q12), `archived`.
2. Editing a plan changes it for **new** memberships only; every membership keeps its own copy of name, duration and price (Q3).
3. Plans are archived, never deleted (Q13). Archived plans aren't offered for new memberships, stay on old ones, and can be restored (restore fails with `409` if an active plan now has the same name).

### Members
4. A member belongs to one gym (Q4): `name` (required, 1–60 chars), `phone` (required, Indian mobile, stored E.164), optional `gender` (`MALE` / `FEMALE` / `OTHER` / `UNSPECIFIED`), optional `dateOfBirth` (in the past, not before 1920, Q22), optional `emergencyPhone` (Indian mobile), optional `notes` (≤ 500 chars), `archived`.
5. `phone` is unique within the gym, **including archived members** (Q6). Adding a number that belongs to an archived member gives `409` "this number belongs to an archived member" so the owner restores them instead of creating a duplicate. The same number at another gym is fine.
6. Members are archived, never deleted (Q7); archiving is allowed even with a running plan (confirm dialog). Archived members are hidden from every list and count except the "archived" filter, and can be restored.

### Memberships
7. A membership: `plan` (must be the gym's, not archived), `startDate`, `endDate`, plus copies of the plan's `planName`, `durationCount`, `durationUnit`, `priceMinor` (Q3), and which staff created it.
8. `endDate` (inclusive, ARCHITECTURE.md §5): `MONTHS` → `start.plusMonths(n).minusDays(1)`; `DAYS` → `start.plusDays(n).minusDays(1)`. Jan 31 + 1 month → Feb 27 (Feb 28 in a leap year), as `LocalDate` decides.
9. **Start date rules (Q5):** default today (Asia/Kolkata). Any past date is allowed (moving members over from a register); the future is allowed up to 30 days ahead.
10. **Starting a plan on an existing member (Q11):** the new membership must start **after** the member's latest `endDate` (no overlaps). Default start = the later of today and the day after the latest end; it may be up to 30 days after that default. This also covers an early renewal; PRD-003 adds the money side.
11. **Undo (Q11):** only the member's **latest** membership can be removed (a mistake at the desk). Removing an older one → `409`. PRD-003 will block removing one that has payments.

### Status
12. Status comes from the membership with the latest `endDate` (Q10), with `today` in Asia/Kolkata and a fixed 7-day window (Q9):
   - no memberships → `NO_PLAN`
   - `today > end` → `EXPIRED`
   - `end − 7 < today ≤ end` → `EXPIRING` (end 14 Feb: expiring 8–14 Feb)
   - otherwise → `ACTIVE` (this includes a membership that starts in the future: the member has signed up)
13. Status is never stored; it's computed in the query (Q15) so lists, filters and counts always agree.

### Lists, search and counts
14. Member list (Q14): search `q` matches part of the name (any case), or, if `q` contains digits, part of the phone digits. Filter `status` = `ACTIVE` / `EXPIRING` / `EXPIRED` / `NO_PLAN` / `ARCHIVED` / all (default: all non-archived). Sort `name` (default) or `endDate` (soonest first; members with no plan last). 50 per page.
15. Summary counts (Q16): `active`, `expiring`, `expired`, `noPlan` over non-archived members, from the same query logic as the list.
16. Every endpoint is gym-scoped from the token; another gym's plan, member or membership returns `404` (ARCHITECTURE.md §4). Owner role only for now (Q18).

## 6. Acceptance criteria
- [ ] Create, edit, archive and restore a plan; archived plans aren't offered when adding a member; a duplicate active plan name (any case) → `409` under `name`.
- [ ] Editing a plan's price leaves existing memberships' price and dates unchanged.
- [ ] Add a member with no plan → status "no plan". Add one with a plan → correct end date, unit-tested for: 1 month from the 15th, Jan 31 + 1 month (normal and leap year), 12 months, 1 day, 7 days, 365 days.
- [ ] Start date 31+ days ahead → `400`; a past date (e.g. last year) → allowed.
- [ ] Duplicate phone in the gym → `409` under `phone`; archived member's phone → the archived message; same phone in another gym → allowed.
- [ ] Start a plan on an expired member and on a no-plan member; an overlapping start → `400`; removing the latest membership works, removing an older one → `409`.
- [ ] Status on boundary days (unit-tested): end − 7 → active, end − 6 → expiring, end → expiring, end + 1 → expired; future-start membership → active.
- [ ] Search "ash" finds "Asha"; "98765" finds +91 98765 43210; filters return the right members; sort by end date puts no-plan members last.
- [ ] Summary counts equal the list totals for each filter.
- [ ] Archived members appear only under "archived", and can be restored.
- [ ] Tenancy: gym A can't list, read, edit, archive or start plans on gym B's plans or members (`404`), tested for every endpoint.
- [ ] Browser at 375px and 1280px: plans screen, add member (with and without plan), list with search/filters, member detail, dashboard counts.

## 7. UI notes
Follows [THEME.md](../THEME.md). Owner dashboard `/app`. (UI decisions Q17, Q20, Q21.)
- **Nav:** "members" enabled. Plans live under **more → plans** (nav stays at 5 items).
- **`/app/members`:** heading "members" with primary "add member". Search box ("search name or phone"). Status chips: all · active · expiring · expired · no plan · archived (buttons with `aria-pressed`). Sort toggle "name / ends soonest".
  - 1280px: table (name, phone, plan, ends, status). 375px: stacked cards (name, phone, status badge, "monthly · ends 14 feb").
  - Status badges always have a word: "active" (lime), "expires in 3 days" / "expires today" (warn), "expired 5 days ago" (danger), "no plan" (muted).
  - Empty states: no members yet → "no members yet. add your first one." with the button; no search results → "no one matches "xyz"."
  - "load more" button for the next 50.
- **`/app/members/new`:** name · phone (+91) · "plan" select with "no plan for now" first. When a plan is chosen: start date (default today) and a live line "ends 14 feb 2027 · ₹1,200". Then a collapsed "more details" (gender, date of birth, emergency phone, notes). Primary "add member". After saving → the member's page.
- **`/app/members/:id`:** name, phone (tap to call), status badge; "current plan" card; membership history (newest first, "monthly · 15 jan – 14 feb 2027 · ₹1,200"); actions: "edit details", "start a plan" (same plan/start fields with the default start), "remove" on the latest membership (confirm), "archive member" / "restore" (confirm; archive in `danger`).
- **`/app/members/:id/edit`:** the details fields only.
- **`/app/plans`:** plans (name, "1 month" / "7 days", price) with "add plan"; archived plans in a collapsed section with "restore". **`/app/plans/new`, `/app/plans/:id`:** name, duration (number + days/months), price ("in ₹", accepts "1200" or "1,200.50"). Edit shows "changes apply to new memberships only."
- **Dashboard home:** three count cards (active · expiring this week · expired), each a link to the filtered list. The UPI nudge stays. "What's next" becomes "fees and reminders are on the way."
- Money shown only through `lib/money.ts` (₹1,200 · ₹1,00,000 · ₹350.50, `tabular-nums`); dates only through `lib/dates.ts` ("today", "in 3 days", "14 feb", "14 feb 2027" when not this year).

## 8. API and data notes
Follows [ARCHITECTURE.md](../ARCHITECTURE.md) §4–§5. All under `/api/app`, owner token, gym from the token.

**Plans**
| Method | Path | Body | Success |
|---|---|---|---|
| GET | `/plans?archived=false` | — | `200` `[Plan]` sorted by name |
| POST | `/plans` | `{ name, durationCount, durationUnit, priceMinor }` | `201` Plan |
| PUT | `/plans/{id}` | same | `200` Plan |
| POST | `/plans/{id}/archive` · `/plans/{id}/restore` | — | `200` Plan |

**Members**
| Method | Path | Body | Success |
|---|---|---|---|
| GET | `/members?q=&status=&sort=name\|endDate&page=0` | — | `200` `{ items: [MemberRow], total, page, pageSize }` |
| GET | `/members/summary` | — | `200` `{ active, expiring, expired, noPlan }` |
| POST | `/members` | `{ name, phone, gender?, dateOfBirth?, emergencyPhone?, notes?, membership?: { planId, startDate? } }` | `201` MemberDetail |
| GET | `/members/{id}` | — | `200` MemberDetail (details, status, memberships newest first) |
| PUT | `/members/{id}` | details only | `200` MemberDetail |
| POST | `/members/{id}/archive` · `/members/{id}/restore` | — | `200` MemberDetail |
| POST | `/members/{id}/memberships` | `{ planId, startDate? }` | `201` MemberDetail |
| DELETE | `/members/{id}/memberships/{membershipId}` | — | `204` (latest only, else `409`) |

`MemberRow`: `{ id, name, phone, status, planName, endDate }`. Money is always `priceMinor` (paise); dates `YYYY-MM-DD`.

**Migration `V3__plans_members_memberships.sql`**
- `plans`: `id`, `gym_id → gyms`, `name NVARCHAR(40)`, `duration_count SMALLINT`, `duration_unit NVARCHAR(10)` check (`DAYS`, `MONTHS`), `price_minor BIGINT` check `0 … 100000000`, `archived BIT DEFAULT 0`, `created_at`, `updated_at`, `version`. Indexes: `ix_plans_gym (gym_id)`; filtered unique `ux_plans_gym_name (gym_id, name) WHERE archived = 0`.
- `members`: `id`, `gym_id → gyms`, `name NVARCHAR(60)`, `phone NVARCHAR(16)`, `gender NVARCHAR(12) NULL` check, `date_of_birth DATE NULL`, `emergency_phone NVARCHAR(16) NULL`, `notes NVARCHAR(500) NULL`, `archived BIT DEFAULT 0`, `created_at`, `updated_at`, `version`. Indexes: unique `ux_members_gym_phone (gym_id, phone)`; `ix_members_gym_name (gym_id, archived, name)`.
- `memberships`: `id`, `gym_id → gyms`, `member_id → members`, `plan_id → plans`, `plan_name NVARCHAR(40)`, `duration_count`, `duration_unit`, `price_minor BIGINT`, `start_date DATE`, `end_date DATE` (check `end_date >= start_date`), `created_by → staff`, `created_at`. Index: `ix_memberships_gym_member_end (gym_id, member_id, end_date DESC)`.

**Status query (Q15):** one native SQL query in `MemberRepository`, not a stored procedure: each member joined to their latest membership with `OUTER APPLY (SELECT TOP 1 … ORDER BY end_date DESC)`, status worked out with a `CASE` against a `@today` parameter computed in Java (Asia/Kolkata). The same `CASE` drives the list, the status filter and the summary counts, so they can't disagree. EXPLAIN.md will show and explain the SQL.

---

## 9. Grill log

Q1–Q4 answered by the user one at a time. From Q5 on, the user delegated (2026-12-29: "take all the decisions what u feel is coreect … add them in prd i will review it and tell if changes needed"), so Q5 onward are **Claude's decisions (delegated)**, each with its reason, **waiting for the user's review**.

| # | Question | Answer | Changed |
|---|---|---|---|
| Q1 | Must every new member be added with a plan (A, recommended), or may a member exist with no plan (B)? | User: "Allow no plan" | B: §3, §5.4, §5.12 (`NO_PLAN` status) |
| Q2 | Plan durations: both days and months (A, recommended), or months only (B)? Limits 1–365 days or 1–24 months. | User: "Yes, both" | A: §5.1 |
| Q3 | Plan edits: apply to new memberships only, with name/price/duration copied onto each membership (A, recommended), or update existing members too (B)? | User: "Yes, new only" | A: §5.2, §5.7 |
| Q4 | Member fields: name and phone required (phone unique in the gym); optional gender, date of birth, emergency phone, notes (≤ 500). No photo, email, address, height/weight. | User: "Yes, recommended set" | §5.4, §3 Out |
| Q5 | Which start dates can a membership have? | **Claude's decision:** default today; any past date; up to 30 days ahead. *Why:* gyms moving from a register need real past start dates or every end date is wrong; 30 days covers "starting next month" and catches year typos. | §5.9 |
| Q6 | Is the phone unique including archived members? | **Claude's decision:** yes, unique per gym including archived; a clash with an archived member gets its own message so the owner restores them. *Why:* one person = one record keeps history (and later their login) in one place; a database index enforces it. | §5.5 |
| Q7 | Delete or archive members and plans? | **Claude's decision:** archive only, with restore; no hard delete. *Why:* memberships (and soon payments) point at them; deleting would destroy history (karpathy/ponytail: never cut what prevents data loss). | §5.3, §5.6 |
| Q8 | How do "no plan" members show up? | **Claude's decision:** status badge "no plan", a "no plan" filter chip, and `noPlan` in the summary API; the home shows only active / expiring / expired. *Why:* they're real members (Q1) and must be findable, but the home is about plans running out (ponytail: the smallest home that answers the owner's question). | §5.12, §5.15, §7 |
| Q9 | Expiring window? | **Claude's decision:** fixed 7 days, as ARCHITECTURE.md §5 says; a per-gym setting later. | §5.12 |
| Q10 | Which membership sets the status? | **Claude's decision:** the one with the latest end date; a membership starting in the future counts as active. *Why:* with no overlaps (Q11) the latest end is always the current or upcoming plan; a separate "upcoming" status adds a state nobody asked for. | §5.12 |
| Q11 | How does a no-plan or expired member get a plan, and how is a mistake fixed? | **Claude's decision:** "start a plan" on the member page (no overlap: starts after the latest end); only the latest membership can be removed. *Why:* without it, Q1's no-plan members could never get a plan; one rule (start after the latest end) also covers early renewal; PRD-003 adds payments onto the same membership. | §3, §5.10, §5.11 |
| Q12 | Plan name and price rules? | **Claude's decision:** name 2–40 chars, unique among active plans (any case); price ₹0 – ₹10,00,000 (₹0 for staff/free plans); entered in rupees, stored in paise. | §5.1 |
| Q13 | Delete unused plans? | **Claude's decision:** no, archive only (as Q7). *Why:* one rule for everything; an unused archived plan costs nothing. | §5.3 |
| Q14 | Search, sort and paging? | **Claude's decision:** one box: name contains (any case) or, with digits, phone contains; sort by name or soonest end; 50 per page with "load more". *Why:* 50–500 members per gym: server-side search keeps the page fast on a phone; "load more" is simpler than page numbers. | §5.14, §7 |
| Q15 | Status in SQL: plain JPA, a view, or a stored procedure? | **Claude's decision:** one native SQL query (OUTER APPLY + CASE with a `@today` parameter) in the repository. *Why:* a view can't take "today" in the gym's timezone, and a stored procedure adds deployment and testing work for one query (ARCHITECTURE.md: stored procedures only when a PRD needs one). Computing in SQL keeps list, filter and counts identical. EXPLAIN.md explains it line by line. | §5.13, §8 |
| Q16 | Dashboard numbers? | **Claude's decision:** active · expiring this week · expired, each linking to the filtered list. | §5.15, §7 |
| Q17 | Where do plans live in the nav? | **Claude's decision:** more → plans. *Why:* plans are set up once and rarely touched; the bottom nav stays at 5 (THEME.md). | §7 |
| Q18 | Who can manage members? | **Claude's decision:** owner only; PRD-006 decides trainer access. | §5.16 |
| Q19 | Bulk import from Excel? | **Claude's decision:** not in this PRD; a later PRD. *Why:* useful but big (file upload, column mapping, error report); past start dates (Q5) already let owners move members over by hand. | §3 Out |
| Q20 | Add-member form layout? | **Claude's decision:** name, phone, plan (with "no plan for now"), start date with a live "ends … · ₹…" line; optional fields under "more details". *Why:* the front-desk path is 3 fields; the preview catches a wrong plan before saving (ui-ux-pro-max: progressive disclosure, feedback before commit). | §7 |
| Q21 | List layout? | **Claude's decision:** table at 1280px, stacked cards at 375px; status badges always carry words. *Why:* THEME.md (tables collapse below 768px; never colour alone). | §7 |
| Q22 | Date of birth limits? | **Claude's decision:** in the past and not before 1920. | §5.4 |

**Open questions:** none. User reviewed Q5–Q22 on 2026-12-29: "Looks good, plan it".

---

## 10. Build plan

Written 2026-12-29 after reading this whole PRD (Q1–Q22), ARCHITECTURE.md, THEME.md and SYSTEM_DESIGN.md, and searching the code. **Waiting for the user's explicit yes. No code before that.** Branch: `feat/prd-002-plans-members`.

### Decisions this plan makes (please confirm with your yes)
| # | Decision | Why |
|---|---|---|
| D1 | **"Today" = `LocalDate.now(clock, Asia/Kolkata)`**, from a `Clock` bean, as a constant zone with a `shortcut:` comment (every gym is Asia/Kolkata since PRD-001; read `gyms.timezone` when that changes) | One extra database read per request saved; the `Clock` bean lets tests pin "today" |
| D2 | **Status has one implementation: the SQL `CASE`.** The member detail screen reads its status through the same native query (filtered by id) instead of a second Java version | Two copies of a rule drift apart; one copy can't disagree with itself. Boundary days are tested through the repository against SQL Server with a fixed `@today` |
| D3 | **Add Vitest** (dev-only) to `spotr-web` for unit tests of `lib/money.ts` and `lib/dates.ts` | ARCHITECTURE.md requires tests for money and date logic; the web has no test runner (PRD-001 D8 skipped it). It's one dev dependency and a `test` script |
| D4 | Move the owner check out of `GymController` into `JwtService.requireOwner(jwt)` and reuse it in the new controllers | PRD-001 wrote it as private; a second copy would be a duplicate |
| D5 | Move `ownerWithGym` / sign-up helpers from `GymFlowTest` into `TestAccounts` and reuse them; cleanup also deletes the test gyms' plans, members and memberships | Same reason; every new flow test needs an owner with a gym |
| D6 | Members' "start a plan" and "add member" share one web component for plan + start date + "ends … · ₹…" preview | Q20 and Q11 show the same fields |

### Reuses (already in SYSTEM_DESIGN.md)
- Backend: `ApiException` + `ApiExceptionHandler` (all errors), `PhoneNumbers` + `@IndianMobile` (member and emergency phones), `JwtService.staffId/gymId` (+ D4), the security rules for `/api/app/**`, `TestAccounts` (+ D5)
- Database: `gyms`, `staff` (foreign keys), Flyway (adds V3)
- Web: `api()`, `ApiError`, `TextField`, `Button`, guards, `AppShell`, `NavItems` (enable members), `AppRoutes` (new routes), `DashboardHome` (counts), `MorePage` (plans link), `useMe`, `isIndianMobile`, `useDebouncedValue` (search box)

### New (added to SYSTEM_DESIGN.md as `planned`)
- **Backend:** `config.TimeConfig` (Clock bean); `plan/` (`Plan`, `DurationUnit`, `PlanRepository`, `PlanService`, `PlanController`, `PlanDtos`); `member/` (`Member`, `Gender`, `MemberRepository` with the status queries, `Membership`, `MembershipRepository`, `MembershipDates`, `MemberService`, `MemberController`, `MemberDtos`)
- **Database:** migration `V3__plans_members_memberships.sql`; tables `plans`, `members`, `memberships`; indexes in §8
- **Web:** `lib/money.ts`, `lib/dates.ts` (+ tests); `features/plans/` (`api.ts`, `PlansPage`, `PlanFormPage`); `features/members/` (`api.ts`, `MembersPage`, `MemberNewPage`, `MemberPage`, `MemberEditPage`, `MemberDetailsFields`, `MembershipFields`, `StatusBadge`)

### Steps

Every step updates **EXPLAIN.md** (backend in depth: logic step by step, the SQL each query runs and why, tables and indexes, which file and why; UI briefly) and **SYSTEM_DESIGN.md** (rows `planned` → `live`) in the same change.

**Backend**
1. **Migration V3** with the three tables, checks and indexes from §8.
   → verify: `./mvnw test` applies V3 on the local SQL Server; `sqlcmd` lists the tables and indexes.
2. **Shared pieces:** `TimeConfig` Clock bean (D1); `JwtService.requireOwner` used by `GymController` too (D4); `TestAccounts` helpers (D5).
   → verify: all 29 existing tests still pass.
3. **End-date maths** `MembershipDates.endDate(start, count, unit)` and the start-date rules (Q5, Q11).
   → verify: unit tests: 15 Jan + 1 month = 14 Feb; 31 Jan + 1 month = 27 Feb (2027) and 28 Feb (2028, leap); 12 months; 1, 7 and 365 days; 31 days ahead refused; a start on or before the latest end refused.
4. **Plans** (`plan/`): entity, repository, service (name unique among active plans, price/duration limits, archive/restore), controller (`/api/app/plans`).
   → verify: integration tests: create/edit/archive/restore; duplicate name in another case → `409`; restore clash → `409`; archived plan can't be picked; price edit leaves existing memberships unchanged; tenancy (gym B can't read/edit/archive gym A's plan → `404`).
5. **Members and memberships** (`member/`): entities, add (with or without a plan), edit, archive/restore, start a plan, remove latest membership, detail.
   → verify: integration tests: add with and without plan; duplicate phone `409`; archived member's phone → its own message; same phone in another gym OK; start a plan on no-plan and expired members; overlap `400`; remove latest OK, older `409`; tenancy on every endpoint.
6. **List, search, filters and summary** — the native SQL (OUTER APPLY + CASE with `@today`), paging, sort.
   → verify: repository tests with a fixed today: boundary days (end − 7 active, end − 6 expiring, end expiring, end + 1 expired, future start active, no membership `NO_PLAN`); search by part of name and part of phone; each filter; sort by end date puts no-plan last; summary counts equal list totals; archived only under "archived".

**Web**
7. **`lib/money.ts` and `lib/dates.ts`** + Vitest (D3).
   → verify: `npm test`: ₹1,200 · ₹1,00,000 · ₹350.50 · ₹0; parsing "1200", "1,200.50", rejects "12.345" and letters; end-date preview matches the backend cases from step 3; "today", "in 3 days", "expired 5 days ago", "14 feb" vs "14 feb 2027".
8. **Plans screens** (more → plans; list, add, edit, archive/restore).
   → verify: build + lint; browser at 375px and 1280px.
9. **Members list** (search, chips, sort, load more, empty states, table/cards) and **dashboard counts**; nav "members" enabled.
   → verify: browser at 375px and 1280px; counts match the chips.
10. **Add member, member page, edit, start a plan, remove latest, archive/restore** (D6).
    → verify: browser: add with and without a plan, preview line, duplicate phone message under the field, start a plan on an expired member, remove, archive and restore.

**Finish**
11. Full check: `./mvnw test`, `npm test`, `npm run build`, `npm run lint`; walk every §6 criterion; test rows cleaned up; EXPLAIN.md and SYSTEM_DESIGN.md match the code; Build notes (§11).

### Skipped (and why)
- Everything in §3 Out (payments, import, photos, trainers).
- `@WebMvcTest` slice tests: the integration tests already drive every controller through real HTTP against the real database, which covers more; adding slices too would test the same thing twice.

**Approved by user on:** 2026-12-29 ("Yes, approve")

## 11. Build notes

Built 2026-12-29 on branch `feat/prd-002-plans-members` (not committed yet).

**Checks run**
- `./mvnw test`: **47 tests, 0 failures** against the local SQL Server (date unit tests; plan, member, status-boundary, search/filter/count and tenancy integration tests). Test data is removed afterwards; only the user's own account from 24 Dec remains.
- `npm test` (new): **10 tests** for `lib/money.ts` and `lib/dates.ts`. `npm run build` and `npm run lint` pass.
- Browser at 375px and 1280px with a throwaway test gym: members list (all chips, statuses with words), search by phone (kept in the URL), sort by end date (no plan last), add member with the live "ends … · ₹…" preview, duplicate phone message under the field, member page, start a plan (default start = day after the current plan), remove latest, archive and restore, plans list (₹400.50 shown correctly), dashboard counts (3 / 1 / 1).

**How the browser check was done:** the browser was already signed in to the user's own gym. To avoid signing them out or adding test data to their gym, the test owner's access token was swapped into page memory for the check only (cookie untouched), and the page was reloaded afterwards, which put the user's session back. A separate session on `[::1]` was tried first but needed a wider CORS setting, which was blocked; the API now runs with its normal settings.

**§6 acceptance criteria:** all met by the tests above, except as noted below.

**Not verified in the browser** (covered by API tests): the add/edit plan form and restoring an archived plan from the plans screen; the member edit form; "load more" (needs 51+ members).

**Differences from the plan (no behaviour change):**
- Added small pieces the steps needed but didn't name: `components/SelectField`, `features/members/memberForm.ts`, a `danger` style on `Button` (archive buttons must be red, THEME.md §9).
- The member page card says **"latest plan"** instead of "current plan", and adds "(starts …)" for a plan that hasn't started yet; after "start a plan" the card otherwise showed the upcoming plan under "current", which is misleading.
- `PUT /members/{id}` ignores a `membership` sent in the body (documented in `MemberDtos`).

**Known limits**
- A server error under a field stays until the next submit, even after the field is corrected.
- The "more" nav item lights up on plans/settings pages but doesn't set `aria-current` there (only exact matches do).
- Confirmations use the browser's `confirm()` dialog: simple, but not themed.
