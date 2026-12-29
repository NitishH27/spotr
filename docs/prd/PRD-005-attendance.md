# PRD-005: Attendance

| | |
|---|---|
| **Status** | Built, waiting for user review (non-stop delegation, see §9) |
| **Area** | both (api + web) |
| **Created** | 2026-12-29 |
| **Depends on** | PRD-004 |

## 1. Problem
Owners don't know who actually comes. A member who stops coming usually doesn't renew, but nobody notices until the plan has lapsed. Paper attendance registers are skipped at busy hours.

## 2. Goal
Members check in by scanning a QR poster at the gym with their phone. The owner sees today's check-ins, how often each member comes, and a list of members with a running plan who haven't come in a while, so they can call them before they drop off.

## 3. Scope
**In:**
- A per-gym check-in code; a printable QR poster at `/app/checkins?tab=poster`; "new code" to retire old posters
- Member self check-in: scan → `/me/checkin?c=<code>` → signed in? check in : sign in, then check in
- One check-in per member per day; repeat scans say "already checked in today"
- Desk check-in and same-day undo from the owner's member page
- Owner screen `/app/checkins`: **today** (list + count), **inactive** (running plan, no visit in 7/14/30 days), **poster**
- Visits this month + last visit on the owner's member page and on the member page; "checked in today ✓" on the member page
- Dashboard: "N checked in today"; nav "check-ins" enabled

**Out:**
- Check-out / time spent, class or batch booking, biometric devices, geofencing
- Trainers recording check-ins (PRD-006 decides roles)
- Attendance charts and exports

## 4. User stories
- As a member, I want to check in by scanning a poster, so that I don't queue at the desk.
- As an owner, I want to see who came today, so that I know how busy the gym is.
- As an owner, I want a list of paying members who stopped coming, so that I can call them before they quit.

## 5. Requirements
1. Every gym has a `checkinCode` (10 random lowercase letters and digits, unique). Existing gyms get one in the migration; new gyms at setup. `POST /api/app/gym/checkin-code` makes a new one (old posters stop working) (Q5).
2. Poster QR encodes `<site>/me/checkin?c=<code>`; the code alone identifies the gym (Q5).
3. `POST /api/me/checkins { code }` (member token): code must be the member's own gym's (`400 "this QR is for a different gym"`); the member must have a plan that has **started and not ended** today (`409 "your plan ended on 14 feb. renew at the desk to check in."` / `"your plan starts on 5 jan"` / `"you don't have a plan yet. ask at the desk."`) (Q3). First scan today → `201 { alreadyCheckedIn: false, … }`; later scans → `200 { alreadyCheckedIn: true }` (no second row) (Q2).
4. Desk: `POST /api/app/members/{id}/checkins` checks the member in today **regardless of plan** (the desk decides, Q4); `DELETE /api/app/members/{id}/checkins/today` removes today's check-in (mistakes, Q10). Archived members → `409`.
5. A check-in stores `checkedInOn` (gym's local date), `checkedInAt` (UTC instant), `source` (`MEMBER` | `STAFF`), `recordedBy` (staff, for desk check-ins) (Q7).
6. `GET /api/app/checkins/today` → `{ count, items: [{ memberId, name, time, source }] }` newest first.
7. `GET /api/app/checkins/inactive?days=7|14|30` → non-archived members whose status is ACTIVE or EXPIRING and whose last visit is before today − days (or never), longest-absent first (Q6). Reuses PRD-002's status SQL.
8. `MemberDetail` (owner) and `MemberHome` (member) gain `lastVisit`, `visitsThisMonth`, and (member) `checkedInToday` (Q9).
9. Tenancy: everything gym-scoped from the token.

## 6. Acceptance criteria
- [ ] Member with a running plan scans their gym's code → checked in; scanning again → "already", still one row.
- [ ] Another gym's code → `400`; expired / not started / no plan → `409` with the right message.
- [ ] Desk check-in works even for an expired member; undo removes only today's row; archived → `409`.
- [ ] New code → the old code stops working.
- [ ] Today list and count; inactive list honours 7/14/30 days, includes never-visited, excludes expired/no-plan/archived.
- [ ] Visits this month and last visit correct on both pages.
- [ ] Tenancy: gym B can't see or change gym A's check-ins; a gym A member can't check in with gym B's code.
- [ ] Browser: poster QR at 1280px, member check-in at 375px, today/inactive tabs.

## 7. UI notes
- **`/app/checkins`** tabs today · inactive · poster (`?tab=`). Today: big count, list "07:42 · Asha Patel · scanned" / "desk". Inactive: days select (7/14/30), rows "Asha Patel · last came 12 dec" / "never came", call + WhatsApp ("hi asha, we miss you at iron house! see you soon? 💪"). Poster: gym name, big QR (black on white), "scan to check in", "print" (`window.print()`, print-only layout hides the nav), "new code" (confirm: "old posters will stop working").
- **`/me/checkin?c=…`**: spinner → big ✓ (300 ms scale-and-fade, THEME.md §8, respects reduced motion) "you're checked in" + "visit 12 this month"; or "already checked in today ✓"; or the error with a link to the member page. Signed out → member sign-in, then back here.
- **Member page `/me`**: "checked in today ✓" or "visits this month: 11".
- **Owner member page**: "last visit 27 dec · 11 visits this month", "check in now" / "undo today's check-in".
- **Dashboard:** "N checked in today" card.

## 8. API and data notes
**Migration `V6__check_ins.sql`**
- `gyms` + `checkin_code NVARCHAR(16)`: backfilled with random codes, then `NOT NULL` + unique index.
- `check_ins`: `id`, `gym_id → gyms`, `member_id → members`, `checked_in_on DATE`, `checked_in_at DATETIMEOFFSET`, `source NVARCHAR(10)` check (`MEMBER`,`STAFF`), `recorded_by → staff NULL`; unique `ux_check_ins_member_day (member_id, checked_in_on)`; index `ix_check_ins_gym_day (gym_id, checked_in_on)`.

**Endpoints:** `POST /api/me/checkins`; `POST /api/app/members/{id}/checkins`, `DELETE /api/app/members/{id}/checkins/today`; `GET /api/app/checkins/today`, `/checkins/inactive?days=`, `/checkins/code`; `POST /api/app/gym/checkin-code`.

---

## 9. Decision log (non-stop delegation)
Delegated on 2026-12-29 ("build till prd 007 non stop … keep track of every decsion u make and why"). All decisions are Claude's; the user reviews them afterwards.

| # | Question | Decision | Why |
|---|---|---|---|
| Q1 | How do members check in? | Scan a QR poster with the phone camera → member page check-in | Outline; no hardware, works on any phone; the member is already signed in from PRD-004 |
| Q2 | Several scans a day? | One check-in per member per day; repeats answer "already checked in" | Counting visits per day is what owners use; a unique index makes duplicates impossible even if two scans race |
| Q3 | Who can check themselves in? | Only members whose plan has started and not ended | A self check-in is "I'm allowed in"; expired members are sent to the desk to renew (that's the moment the gym wants) |
| Q4 | Desk check-in? | Yes, from the member page, for any non-archived member | For members without a phone, and the desk can let someone in on a grace day |
| Q5 | Stop people checking in from home? | A secret per-gym code inside the QR, changeable ("new code") | Without it anyone could check in from anywhere with a guessable URL; a code the owner can rotate is the simplest guard (geofencing needs location permission and is unreliable indoors) |
| Q6 | "Inactive" definition? | Running plan (ACTIVE/EXPIRING) and no visit in the last 7/14/30 days (or never) | These are the people still paying but drifting: the ones a call can save. Expired members are already in PRD-003 renewals |
| Q7 | What to store? | Local date + exact time + source + who (for desk) | The date powers "one per day" and monthly counts in the gym's timezone; the time shows on the today list |
| Q8 | Check out / duration? | No | Not asked for; doubles the scanning (ponytail) |
| Q9 | Where do numbers show? | Visits this month + last visit on both member pages; today's count on the dashboard | The questions owners and members actually ask |
| Q10 | Fix a wrong check-in? | Desk can remove **today's** check-in | No money involved, so deleting is fine; only today, so history can't be rewritten later |
| Q11 | QR component? | Rename `UpiQr` to a general `QrImage` and reuse it | Same black-on-white QR need; one component instead of two (reuse before create) |
| Q12 | Check-in SQL? | Today and monthly counts via derived queries; "inactive" via native SQL reusing PRD-002's `CURRENT` status piece + `OUTER APPLY` for the last visit | Consistent with the status the rest of the app shows; one shared definition of "active" |
| Q13 | "We miss you" WhatsApp text? | "hi asha, we miss you at iron house! see you soon? 💪" | Friendly, never shaming (THEME.md §10) |

| Q14 | Today's list query: native SQL or JPQL? | JPQL (changed while building) | Native SQL returned SQL Server's own `DateTimeOffset` type, which Spring can't map to `Instant` (a test caught it); JPQL goes through the entities, so Hibernate converts the type |

**Open questions:** none.

---

## 10. Build plan
Written 2026-12-29. **Approved under the non-stop delegation** (quote in §9).

**Reuses:** `MemberRepository.CURRENT` (inactive query), `MemberService` (member load, detail, home), `JwtService` checks, `TimeConfig`, `ApiException`, `TestAccounts`; web `UpiQr` → renamed `QrImage`, `lib/whatsapp.ts`, `lib/dates.ts`, `StatusBadge`, member-area auth, `NavItems`, `DashboardHome`, `AppRoutes`.
**New:** V6; `attendance/` (`CheckIn`, `CheckInSource`, `CheckInRepository`, `AttendanceService`, `AttendanceController`, `MemberCheckInController`, `AttendanceDtos`); `Gym.checkinCode` + `GymService.regenerateCheckinCode`; web `features/attendance/` (`api.ts`, `CheckInsPage`), `features/member-area/CheckInPage`, `lib/whatsapp.missYouMessage`.

1. V6 migration (with backfill) → verify: applied; existing gyms got codes.
2. Check-in rules, desk check-in/undo, code rotation, today/inactive, member/owner page numbers → verify: flow tests for every §6 criterion.
3. Web: check-ins screen (today, inactive, poster + print), member check-in page with sign-in return, member/owner page numbers, dashboard card, nav → verify: build, lint, tests, browser.
4. EXPLAIN.md (backend in depth), SYSTEM_DESIGN.md, build notes.

**Skipped:** §3 Out.

## 11. Build notes
Built 2026-12-29 on the shared branch `feat/prd-002-plans-members` (nothing committed yet).

**Checks run**
- `./mvnw test`: **66 tests, 0 failures** (new `AttendanceFlowTest`: 5 tests covering every §6 criterion including tenancy). V6 backfilled codes for existing gyms (the user's own gym got one).
- `npm test`: **17 tests** (+ "we miss you" message). `npm run build` and `npm run lint` pass (two lint warnings from the first draft fixed).
- Browser: at 375px, the poster link while signed out → member sign-in → back to the check-in → "you're checked in · visit 1 this month"; scanning again → "already checked in today"; wrong code → "this QR is for a different gym". At 1280px, owner today tab (time, name, "scanned") and the poster with print/new-code. Test data deleted; the user's session untouched.

**Bug found and fixed in the browser check:** after signing in from a check-in link, the member landed on `/me` instead of the check-in, because the sign-in route's own "already signed in → /me" redirect won the race; it now follows `next` too (only `/me/…` paths).

**Changes while building (logged in §9):** Q14 (today's list in JPQL, not native SQL).

**Not verified:** printing on paper (the print styles were checked in code only); the inactive tab and desk check-in/undo in the browser (API tests cover them); scanning the poster with a real phone camera.

**Known limits:** a static code can be photographed and used from outside the gym until the owner makes a new one (Q5 trade-off); no check-out.

**Review fixes (2026-12-29, after a full testing pass):** the member's own check-in uses the plan running today, not the newest one, so an early renewal no longer blocks it (test added).
