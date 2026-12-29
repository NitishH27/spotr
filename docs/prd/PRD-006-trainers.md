# PRD-006: Trainers

| | |
|---|---|
| **Status** | Built, waiting for user review (non-stop delegation, see §9) |
| **Area** | both (api + web) |
| **Created** | 2026-12-29 |
| **Depends on** | PRD-001, PRD-002, PRD-003, PRD-005 |

## 1. Problem
Only the owner can use spotr. Trainers can't look up a member or check someone in at the desk, personal-training (PT) packages are tracked in a notebook, and nobody knows how many PT sessions a member has left.

## 2. Goal
The owner invites trainers with a link. Trainers sign in with their own email and password and can look up members, check them in, and log PT sessions for their own clients, but can't touch money, plans or settings. The owner sells PT packages (sessions with a trainer), sees sessions used/left, and sets each trainer's weekly shifts.

## 3. Scope
**In:**
- Invite a trainer (name + phone) → a single-use link valid 7 days, shared on WhatsApp; the trainer opens `/join/<token>`, sets email + password, and is signed in
- Trainer list (more → trainers): turn a trainer off / on, edit weekly shifts (same editor as gym timings)
- Role `TRAINER`: read members and plans, desk check-in/undo, today's check-ins, PT sessions for their own clients; **no** money, plans editing, member editing, settings or trainer management
- PT packages on a member: trainer, number of sessions, price, start date; sold and **paid upfront** (UPI or cash, recorded as a payment, counted in the month's collection)
- Log a PT session (owner, or the package's trainer); sessions left shown; delete a session logged today (mistakes)
- Trainer home: "my clients" (their PT packages with sessions left)

**Out:**
- Trainer salaries/commissions, timetables or class booking, PT session scheduling, trainer ratings
- PT packages paid in parts or with expiry dates (Q8, Q9)
- Front-desk role (later PRD)
- Email invites and password reset (PRD-008)

## 4. User stories
- As an owner, I want to add my trainers in a minute without collecting their passwords.
- As a trainer, I want to look up a member and check them in at the desk.
- As a trainer, I want to log a PT session and see how many my client has left.
- As an owner, I want trainers to see members but not my money.

## 5. Requirements
1. `POST /api/app/trainers/invites {name, phone}` (owner): phone must not belong to any staff (`409`); creates an invite (token stored as SHA-256, 7 days, single use) and returns `{ link token, expiresAt }` once (Q1, Q2).
2. `GET /api/public/invites/{token}` → `{ gymName, name, phone }` or `404 "this invite link has expired or was already used"`. `POST /api/auth/staff/accept-invite {token, email, password}` → creates a `TRAINER` in the inviting gym with the invite's name and phone, marks the invite used, signs them in (same session + cookie as sign-in) (Q3).
3. `staff.active`: owner turns trainers off/on (`POST /api/app/trainers/{id}/deactivate|activate`); a turned-off trainer can't sign in or refresh (`401 "your account is turned off. ask the gym owner."`), so they're out within 15 minutes (Q4). Owners can't be turned off.
4. `GET /api/app/trainers` (owner) → trainers (name, phone, email, active, shifts) + pending invites. `PUT /api/app/trainers/{id}/shifts` with an `OpeningHours` body (same rules as gym timings) (Q5).
5. **Permissions (Q6):**
   | Allowed for trainers | Owner only |
   |---|---|
   | `GET /app/me`, `GET /app/members…` (list, summary, detail), `GET /app/plans`, desk check-in/undo, `GET /app/checkins/today`, PT session log/delete (own clients), `GET /app/pt/mine`, `GET /app/trainers/me` (own shifts) | everything else: member create/edit/archive/start plan, payments and fees, plans editing, gym settings and check-in code, inactive list, trainers, selling PT |
6. **PT package** (Q7–Q9): `POST /api/app/members/{id}/pt-packages {trainerId, sessions (1–200), priceMinor, startDate?, method}` (owner): trainer must be an active trainer of the gym; creates the package and, if price > 0, a payment for the full price (method UPI/CASH, date = start date ≤ today). Payments now point at a membership **or** a PT package.
7. `POST /api/app/pt-packages/{id}/sessions` (owner, or the package's trainer): sessions used < total (`409 "no sessions left"`); date = today. `DELETE /api/app/pt-sessions/{id}`: only sessions logged today; trainers only their own packages' sessions (Q10).
8. `MemberDetail.ptPackages[]`: trainer name, sessions total/used, price, start, sessions (dates). `GET /api/app/pt/mine` (trainer): their packages with member name and sessions left.
9. The month's collection includes PT payments (Q11); the payments list names them "PT · <trainer>". Dues never include PT (paid upfront).
10. Tenancy as always; a trainer only ever sees their own gym.

## 6. Acceptance criteria
- [ ] Invite → accept → trainer signed in with role TRAINER in the owner's gym; the link can't be used twice; expired link → 404; phone already a staff member → 409.
- [ ] Trainer can list/read members, check in, read plans; gets 403 on fees, payments, member create/edit, plans write, gym settings, trainers, selling PT.
- [ ] Turned-off trainer: sign-in 401, refresh 401; turned back on: works. Owner can't be turned off.
- [ ] Shifts saved and validated like gym timings.
- [ ] Sell PT (10 sessions, ₹6,000, cash) → payment counted in this month's cash; log 10 sessions → 11th 409; trainer B can't log for trainer A's package (403); delete today's session works, an older one 409.
- [ ] Tenancy: gym B can't see or act on gym A's trainers, invites, packages or sessions.
- [ ] Browser: invite + WhatsApp share link, join page, trainer view (limited nav, my clients), PT on member page.

## 7. UI notes
- **more → trainers** (`/app/trainers`, owner): list (name, phone, "off" tag), "invite trainer" (name + phone) → link box with "copy" and "send on WhatsApp" ("hi ravi, join iron house on spotr: <link>"), pending invites, per trainer: "shifts" (OpeningHoursEditor), "turn off"/"turn on" (danger, confirm).
- **`/join/:token`** (public): wordmark, "join <gym> as a trainer", name + phone shown, email + password (checklist) → "join" → `/app`.
- **Trainer view:** nav = home · members · check-ins · more (fees hidden); home = "my clients" (member, sessions left, "log session"); more = "my shifts" (read-only) + sign out. Member page for trainers: no money, no plan/edit/archive actions; PT section with "log session" on their packages.
- **Owner member page:** PT section: packages ("10 sessions with Ravi · 4 left · ₹6,000"), "log session", sessions list (today's can be deleted), "sell PT package" (trainer, sessions, price, UPI/cash).

## 8. API and data notes
**Migration `V7__trainers_pt.sql`**
- `staff`: `ck_staff_role` → `OWNER`, `TRAINER`; + `active BIT NOT NULL DEFAULT 1`; + `shifts NVARCHAR(MAX) NULL` (JSON, `ISJSON`).
- `trainer_invites`: `id`, `gym_id`, `name NVARCHAR(50)`, `phone NVARCHAR(16)`, `token_hash CHAR(64)` unique, `expires_at`, `accepted_at NULL`, `created_by → staff`, `created_at`; index on `gym_id`.
- `pt_packages`: `id`, `gym_id`, `member_id`, `trainer_id → staff`, `sessions_total SMALLINT` (1–200), `price_minor BIGINT ≥ 0`, `start_date DATE`, `created_by`, `created_at`; indexes `(gym_id, member_id)`, `(gym_id, trainer_id)`.
- `pt_sessions`: `id`, `gym_id`, `package_id → pt_packages`, `session_on DATE`, `logged_by → staff`, `created_at`; index `(gym_id, package_id)`.
- `payments`: `membership_id` becomes nullable, + `pt_package_id → pt_packages NULL`, check "exactly one of the two".

---

## 9. Decision log (non-stop delegation)
Delegated on 2026-12-29 ("build till prd 007 non stop … keep track of every decsion u make and why"). All decisions are Claude's; the user reviews them afterwards.

| # | Question | Decision | Why |
|---|---|---|---|
| Q1 | How do trainers get an account? | Owner creates an **invite link**, shares it on WhatsApp; the trainer sets their own email + password | No email sending exists (PRD-008 is later) and owners shouldn't know trainers' passwords; WhatsApp is how gyms already talk (ARCHITECTURE.md §6) |
| Q2 | Invite rules? | Single use, 7 days, token stored only as SHA-256 | Same reasoning as refresh tokens: a link is a password until used |
| Q3 | What does the trainer type? | Email + password (8–72, live checklist); name and phone come from the invite | Reuses the staff sign-in exactly (PRD-001); phone stays unique across staff |
| Q4 | Removing a trainer? | Turn off (`active = false`), never delete | Their check-ins and PT sessions point at them (history); turning off blocks sign-in and refresh |
| Q5 | Trainer schedules? | Weekly shifts per trainer, using the gym-timings format and editor | Outline asked for schedules; reusing `OpeningHours` and its editor is near-free (reuse before create); class booking is out |
| Q6 | What can trainers do? | Read members/plans, check in, PT sessions for own clients; nothing with money, settings or editing | Least privilege: trainers need lookups and the desk, owners keep money and setup. Trainers do **see** members' dues on the member page (accepted for MVP: hiding money from the read view needs separate DTOs; all money **actions** are blocked) |
| Q7 | PT package shape? | Member + trainer + number of sessions + price + start date | The smallest thing that answers "how many sessions left?" |
| Q8 | PT payments? | **Paid upfront**: selling records one payment for the full price (UPI/cash) | Gyms usually take PT fees in advance; supporting part-payments would need PT in the dues list and balances (ponytail: not asked for) |
| Q9 | PT expiry? | None | Not asked for; adds date rules and disputes; can be added with a date column later |
| Q10 | Fix a wrong session? | Delete a session logged **today** (trainer: own clients only) | No money attached; today-only keeps history honest |
| Q11 | Store PT payments where? | Same `payments` table: `membership_id` or `pt_package_id` (exactly one) | One collection report and one void flow for all money; a check constraint keeps each payment attached to exactly one thing |
| Q12 | Trainer home? | "My clients" list instead of the owner dashboard | Trainers don't need gym counts or money; they need their clients and sessions left |
| Q13 | Public endpoint path for invite info? | `/api/public/invites/{token}` (opens `/api/public/**` to everyone) | ARCHITECTURE.md's route group for unauthenticated pages; PRD-007's gym page uses it too |

| Q14 | Owner-only endpoints with an invalid body from a trainer? | Accepted: they get 400 (validation) before 403 (found while testing) | Spring validates the body before the method's owner check runs; nothing is changed either way. Moving checks into URL rules would split permissions across two places |

**Open questions:** none.

---

## 10. Build plan
Written 2026-12-29. **Approved under the non-stop delegation** (quote in §9).

**Reuses:** `Staff`, `StaffRepository`, `StaffAuthService.sessionFor` (accept-invite signs in like sign-up), `RefreshTokenService.newRawToken/hash` (invite tokens), `OpeningHours` + `OpeningHoursEditor` (shifts), `PhoneNumbers`, `PaymentRules`, `Payment` (+ `ptPackageId`), `AttendanceService` (trainer check-ins), `JwtService` (+ `requireStaff`), `PasswordField`/`PasswordChecklist`, `QrImage`-free; `whatsappLink`.
**New:** V7; `trainer/` (`TrainerInvite`, `TrainerInviteRepository`, `TrainerService`, `TrainerController`, `TrainerDtos`); `pt/` (`PtPackage`, `PtSession`, repositories, `PtService`, `PtController`, `PtDtos`); web `features/trainers/` (`TrainersPage`, `JoinPage`, `api.ts`), `features/pt/` (`PtSection`, `MyClients`, `api.ts`), role-aware nav/home/member page.

1. V7 migration → verify: applied, constraints listed.
2. Trainer role, invites, accept, activate/deactivate, shifts; permission changes across controllers → verify: flow tests for every §6 trainer criterion.
3. PT packages, sessions, PT payments in collection → verify: flow tests.
4. Web: trainers screen, join page, trainer view (nav/home/member page), PT section → verify: build, lint, tests, browser.
5. EXPLAIN.md (backend in depth), SYSTEM_DESIGN.md, build notes.

**Skipped:** §3 Out.

## 11. Build notes
Built 2026-12-29 under the non-stop delegation. **Status: built, waiting for user review.**

**What ran and passed**
- Backend: `mvnw test`: **71 tests, 0 failures** (5 new in `TrainerFlowTest`: invites, trainer permissions, turn off/on + shifts, PT packages/sessions/payments, tenancy).
- Web: `npm run build`, `npm run lint` clean; 17 tests pass.
- Browser (throwaway gym, deleted afterwards; your own gym untouched): join page shows gym and name; trainers list + pending invite; shifts editor; PT card logs a session (9 → 8 left); sell form; as the trainer: nav without fees, "my clients" (8 left of 10), "my shifts", member page without money actions or PT price; 375px with no sideways scroll.

**Changes from the plan (and why)**
- PT web code lives in `features/members/PtSection.tsx` + `members/api.ts` and `app-shell/TrainerHome.tsx`, not a separate `features/pt/`: PT data arrives on the member detail and its mutations reuse `useMemberMutation`; a separate folder would duplicate that plumbing.
- No `JwtService.requireStaff`: every `/api/app/**` route already needs a staff token, so `requireGymId` is enough for "any staff".
- PT repositories are two top-level files: Spring Data ignores repository interfaces nested in a class (the app failed to start until they were split).
- `PtReader` added (not in the plan) to break a MemberService ↔ PtService dependency loop.
- Q14 (new): a trainer posting an *invalid* body to an owner-only endpoint gets 400 before 403; nothing is changed either way.

**Fixed along the way**
- `OpeningHoursEditor` switch knob was drawn outside its track, covering "open" (also on gym settings). Fixed with `left-0`.
- Dashboard copy: "what's next: your public gym page is on the way." (trainers are no longer "on the way").

**Not verified**
- Accepting an invite in the browser: doing it would have replaced your own signed-in session cookie. It is covered by `TrainerFlowTest` (201, role TRAINER, single use, expiry).
- Sending the invite on real WhatsApp (link building is the existing tested `whatsappLink`).
- A turned-off trainer who is mid-session keeps working until their 15-minute access token runs out (by design: refresh is refused).

**Review fixes (2026-12-29, after a full testing pass):** logging a PT session locks the package row (test: 8 parallel taps on a 2-session package → 2 sessions); signing in clears cached data (trainer joining on the owner's phone); `useIsOwner` is true only for a known OWNER.
