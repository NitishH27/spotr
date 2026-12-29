# PRD-004: Member login and member page

| | |
|---|---|
| **Status** | Built, waiting for user review (non-stop delegation, see §9) |
| **Area** | both (api + web) |
| **Created** | 2026-12-29 |
| **Depends on** | PRD-002, PRD-003 |

## 1. Problem
Members have to ask the front desk "when does my plan end?" and "how much do I owe?". They can't see their own plan, dues or payments, and can't pay their gym by UPI on their own.

## 2. Goal
A member opens spotr on their phone, signs in with their mobile number and a one-time code (no password), and sees their plan, how many days are left, what they owe (with a one-tap UPI pay link), their payments, and their gym's timings and contact.

## 3. Scope
**In:**
- Phone + OTP sign-in for members (`/me/signin`), choose a gym if the number is a member at more than one
- Stay signed in (same two-token design as staff, separate cookie), sign out (this device)
- `SmsSender` interface with a dev implementation that prints the code in the API log (ARCHITECTURE.md §6)
- Member page `/me`: name, status + days left, latest plan, balance with "pay ₹… by UPI", renewal amount when expiring/expired, payment history, gym card (address, timings, call / WhatsApp the gym), sign out
- OTP limits: 6 digits, 5 minutes, 5 tries, 30 s between requests, 5 requests per hour per number

**Out:**
- A real SMS provider and DLT registration (decided later; only `SmsSender` changes)
- Members editing their profile, members marking their own payment as paid (ARCHITECTURE.md §5: staff confirm UPI)
- Check-in from the member page (PRD-005), PT sessions (PRD-006)
- Push notifications, app install

## 4. User stories
- As a member, I want to sign in with just my number and a code, so that I don't need another password.
- As a member, I want to see "23 days left", so that I know when to renew.
- As a member, I want to pay what I owe straight from the page by UPI, so that I don't queue at the desk.

## 5. Requirements
1. `POST /api/auth/member/otp {phone}`: normalises the phone (400 if not an Indian mobile). Always answers `202 { "message": "if this number is registered with a gym, a code is on its way" }` (Q3). It always stores an OTP row (so limits behave the same for every number), but only **sends** the SMS when a non-archived member has that phone.
2. Limits (Q4): a new code for the same number at most every 30 s and 5 per rolling hour → `429` with the wait in the message. Codes: 6 random digits, valid 5 minutes, 5 wrong tries max, single use. Stored as HMAC-SHA256 (Q5), never in plain text; phones are masked in logs.
3. `POST /api/auth/member/verify {phone, code, memberId?}`: checks the **latest** unused, unexpired code for the number.
   - wrong / expired / used up → `401 "that code is wrong or expired"` (a wrong code counts a try; the 5th wrong try burns the code)
   - right, number is a member at 0 gyms (non-archived) → `401 "this number isn't registered with a gym yet. ask at your gym's desk."`
   - right, 1 gym → signed in: `200 { accessToken, member: { id, name, gymName } }` + cookie `spotr_mrt`
   - right, several gyms and no/unknown `memberId` → `200 { choices: [{ memberId, gymName }] }` **without** using up the code; the page asks "which gym?" and sends `memberId` (Q2)
4. Member tokens (Q6): access JWT 15 min with `sub` = member id, `scope` = `member`, `gymId`; refresh token 30 days, rotated, stored as SHA-256 in `member_refresh_tokens`; cookie `spotr_mrt`, `HttpOnly; Secure; SameSite=Strict; Path=/api/auth/member`. `POST /api/auth/member/refresh`, `POST /api/auth/member/logout` like staff.
5. `/api/me/**` needs `scope=member`; `/api/app/**` keeps needing `scope=staff` (a member token can't open owner screens and vice versa). An archived member's token stops working at the next refresh (refresh refuses archived members).
6. `GET /api/me` → `MemberHome`: member (name, phone), gym (name, contact phone, UPI ID, address, opening hours), status (same SQL as PRD-002), latest membership with money (PRD-003), `renewMinor` (Q8), payments of all memberships (non-voided, newest first, max 20).
7. Renewal amount (Q8): if the latest plan is EXPIRING/EXPIRED and fully paid, `renewMinor` = that plan's **current** price if the plan is still offered, else the price on the membership; otherwise null.

## 6. Acceptance criteria
- [ ] Request a code for a member's number → SMS sent (dev log); for an unknown number → same 202, nothing sent.
- [ ] Two requests within 30 s → `429`; the 6th in an hour → `429`.
- [ ] Right code → signed in, cookie set; wrong code ×5 → the code stops working even if right afterwards; expired code (5 min) → `401`; a used code can't be reused.
- [ ] Member at two gyms → choices returned, code still valid; verify again with a `memberId` → signed in to that gym.
- [ ] Archived member → can't sign in; refresh refused.
- [ ] Member token → `200` on `/api/me`, `403` on `/api/app/me`; staff token → `403` on `/api/me`.
- [ ] `/api/me` shows only the signed-in member's own data (tenancy: the member and gym come from the token).
- [ ] Refresh rotation and sign-out work like staff (old cookie `401` after rotation).
- [ ] OTP table holds no plain codes.
- [ ] Browser at 375px: sign in, choose gym, member page with days left, pay link, timings, sign out.

## 7. UI notes
Member pages are phone-first, single column, max 28rem (THEME.md §4), lazy-loaded so members never download the owner dashboard (ARCHITECTURE.md §7).
- **`/me/signin`:** wordmark, "check your plan", mobile (+91) → "send code"; then 6-digit code box (`inputMode="numeric"`, `autoComplete="one-time-code"`), "resend" after 30 s countdown, "use another number". If several gyms: a list of gym names to tap.
- **`/me`:** gym name small on top; member name; **big days-left number** (Display style: "23" + "days left"; "ends today"; "ended 5 days ago"; "no plan yet — ask at the desk"); status badge; plan + dates. Dues card: "₹700 left" + primary **"pay ₹700 by UPI"** (opens the UPI app; note "after paying, show the desk your UPI receipt so they can mark it paid"). When expiring/expired and paid: "renew: pay ₹1,200 by UPI" (same note). Payments list. Gym card: address, today's timings + the week, call and WhatsApp buttons. "sign out".
- Errors under fields; spinners on submit.

## 8. API and data notes
**Migration `V5__member_auth.sql`**
- `member_otps`: `id`, `phone NVARCHAR(16)`, `code_hash CHAR(64)`, `expires_at`, `attempts INT DEFAULT 0`, `consumed_at NULL`, `created_at`; index `ix_member_otps_phone_created (phone, created_at DESC)`. **No `gym_id`**: a code belongs to a phone number before we know the gym (documented exception to the tenancy rule, Q10).
- `member_refresh_tokens`: `id`, `member_id → members ON DELETE CASCADE`, `token_hash CHAR(64)` unique, `expires_at`, `revoked_at NULL`, `created_at`; index on `member_id`.

**Endpoints:** `POST /api/auth/member/otp`, `/verify`, `/refresh`, `/logout`; `GET /api/me`.

---

## 9. Decision log (non-stop delegation)
Delegated on 2026-12-29 ("build till prd 007 non stop … keep track of every decsion u make and why"). All decisions are Claude's; the user reviews them afterwards.

| # | Question | Decision | Why |
|---|---|---|---|
| Q1 | How do members sign in? | Phone + 6-digit OTP via `SmsSender`; dev sender prints the code in the API log | Product decision from the start (phone + OTP); ARCHITECTURE.md §6 allows exactly this interface ahead of the provider decision |
| Q2 | Same phone at two gyms? | Verify returns the gym choices without using up the code; the page asks "which gym?" | ARCHITECTURE.md: a person at two gyms is two members. Asking once at sign-in is simpler than switching gyms inside the page |
| Q3 | Reveal whether a number is registered when asking for a code? | No: same answer always; a code row is stored for every request, the SMS only sent for members | Otherwise anyone could probe which numbers go to which gym (privacy); storing rows for all keeps the rate limits identical |
| Q4 | OTP limits? | 6 digits, 5 min, 5 tries, 30 s gap, 5/hour/number | ARCHITECTURE.md §4 (5 min, 5 attempts) + common SMS-abuse limits; enforced from the OTP table itself, since there's no Redis (rate limiting was deferred for lack of a store) |
| Q5 | How to store codes? | HMAC-SHA256(phone + code) keyed with the server secret | Only 1,000,000 possible codes: a plain SHA-256 could be reversed in seconds from a leaked table; the key makes that impossible without the server secret |
| Q6 | Member tokens? | Same design as staff (15-min JWT in memory + rotating 30-day refresh cookie), separate table and cookie (`spotr_mrt`, path `/api/auth/member`) | Reuse a reviewed design (PRD-001); separate cookie/path so a staff session and a member session in the same browser never collide |
| Q7 | Reuse staff refresh-token code? | Share the token maker and hash (`RefreshTokenService.newRawToken()`, `hash()`), separate entity/table | Tokens point at different tables (staff vs members); a shared table with two nullable foreign keys would be harder to read and to constrain |
| Q8 | "Renew now" amount? | Fully paid + expiring/expired → the plan's current price (or the old price if the plan is no longer offered) | The member pays what the desk would charge today; staff still record it (spotr never confirms UPI itself) |
| Q9 | Can members change anything? | No, read-only | Smallest useful member page (ponytail); edits stay with the gym |
| Q10 | Tenancy for OTPs? | `member_otps` has no `gym_id` | A code is for a phone before any gym is known; it holds no gym data. The member lookup by phone across gyms is the one deliberate cross-gym query, used only at sign-in and only returning gym names to the person holding the code |
| Q11 | One web app, two kinds of sign-in? | `lib/api.ts` keeps two in-memory tokens and picks by path: `/me…` and `/auth/member…` use the member token and member refresh; everything else uses staff | One fetch helper (reuse), and the member area can't accidentally send a staff token or the other way round |
| Q12 | Payment history on the member page? | Non-voided payments of all memberships, newest 20 | Members care about money that counted; voided ones are internal corrections |
| Q13 | QR on the member page? | No, a "pay by UPI" link button | On their own phone a member taps a link; a QR is for scanning with a second device (the desk) |
| Q14 | Show gym timings? | Yes: today's line + the whole week (from PRD-001 opening hours) | Common question at the desk; data already exists |

| Q15 | How to mask phones in logs? | `+91*****43210` (asterisks; changed while building from "•") | The Windows console printed the "•" dots as "?"; asterisks read the same everywhere |
| Q16 | Can someone lock a member out by asking for codes for their number? (found while testing) | User: "Yes, add them" (to per-IP limits). Claude's design: the 30-second gap and 5 an hour are per number **per IP**; new caps of 15 an hour per number (all IPs, SMS cost) and 20 an hour per IP (all numbers); any open code of the number works, not only the newest; a wrong guess uses a try on every open code | A stranger's requests used to use up the member's own limit and replace their code. Per-IP buckets keep each person's limit their own; accepting any open code means a newer code can't cancel yours; counting wrong guesses on all open codes keeps "5 wrong guesses and it's over" |

**Open questions:** none.

---

## 10. Build plan
Written 2026-12-29. **Approved under the non-stop delegation** (quote in §9).

**Reuses:** `PhoneNumbers`, `ApiException`, `JwtService` (+ `issueMember`), `RefreshTokenService` static token helpers, `SecurityConfig` (+ `/api/me/**` rule), `MemberRepository.statusOf`, `MemberDtos.MembershipDto` + `PaymentRepository` (money), `PlanService`, `OpeningHours`, `TimeConfig`, `TestAccounts`; web `lib/api.ts` (+ member realm), `TextField`, `Button`, `Wordmark`, `StatusBadge`, `lib/dates`, `lib/money`, `lib/upi`, `OpeningHours` type.
**New:** V5; `memberauth/` (`MemberOtp`, `MemberOtpRepository`, `MemberRefreshToken`, `MemberRefreshTokenRepository`, `SmsSender`, `DevSmsSender`, `MemberAuthService`, `MemberAuthController`, `MemberAuthDtos`); `member/MeController` + `MemberHome` DTO; web `features/member-area/` (`MemberAuthProvider`/`useMemberAuth`, `MemberSignInPage`, `MemberHomePage`, `MemberArea` routes).

1. V5 migration → verify: applied, tables listed.
2. OTP request/verify with limits, HMAC, choices; member tokens; refresh/logout → verify: flow tests for every §6 auth criterion (a test `SmsSender` captures codes).
3. `/api/me` + security split → verify: tests (member vs staff tokens, own data only, renew amount).
4. Web member realm in `lib/api.ts`, sign-in page, member page, lazy `/me` area → verify: build, lint, browser at 375px.
5. EXPLAIN.md (backend in depth), SYSTEM_DESIGN.md, build notes.

**Skipped:** everything in §3 Out.

## 11. Build notes
Built 2026-12-29 on the shared branch `feat/prd-002-plans-members` (nothing committed yet).

**Checks run**
- `./mvnw test`: **61 tests, 0 failures** (new `MemberAuthFlowTest`: 6 tests covering every §6 auth criterion, using a capturing `SmsSender` in place of the dev one).
- `npm test`: **16 tests** (new `api.test.ts` for `realmOf`). `npm run build` and `npm run lint` pass; the member area is its own lazy chunk (~9 kB).
- Browser at 375px with a throwaway gym: requested a code, read it from the API's dev SMS log line, signed in, member page (20 days left, ₹700 left with a correct `upi://pay…am=700.00…` link, ₹1,000 cash payment, today's timings), reload kept the member signed in, sign out. The owner's own session in the same browser stayed signed in (separate cookie, Q6). Test data, codes and member tokens deleted.

**Changes while building:** Q15 (log masking uses `*`); `MemberAuthService.verify` uses `@Transactional(noRollbackFor = ApiException.class)` so failed tries are saved even though the method throws (otherwise the 5-try limit could never be reached), which is explained in EXPLAIN.md.

**Not verified:** a real SMS provider (none chosen); the "which gym?" screen in the browser (covered by the API test); paying by UPI from a real phone.

**Known limits:** codes are printed in the API log in development (`DevSmsSender`, marked `shortcut:`) and must be replaced before launch; members can't edit anything (Q9).

**Review fixes (2026-12-29, after a full testing pass):** each OTP try is counted with one atomic `UPDATE … attempts + 1 WHERE attempts < 5`, so parallel wrong guesses can't share a count (test: 20 parallel wrong guesses, then the right code is refused).

**Per-IP limits (2026-12-29, user: "Yes, add them"):** V9 adds `member_otps.request_ip`. Limits now: 30 s gap and 5/hour per number per IP, 15/hour per number, 20/hour per IP. Verify accepts any open code (Q16). The API reads the visitor's IP from the connection, trusting `X-Forwarded-For` only from a proxy on a private network (`server.forward-headers-strategy: native`). Tests: a stranger's 5 requests from another IP neither block nor cancel the member's code; one IP is stopped after 20 numbers; one number after 15 codes from 15 IPs. Known limit: someone with several IPs can still reach the 15/hour cost cap for one number, and 5 wrong guesses still end the open codes (true of any code limit).
