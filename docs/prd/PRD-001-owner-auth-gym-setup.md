# PRD-001: Owner sign-up and gym setup

| | |
|---|---|
| **Status** | Done (confirmed by user 2026-12-24) |
| **Area** | both (api + web) |
| **Created** | 2026-12-24 |
| **Depends on** | none |

## 1. Problem
spotr has no accounts and no gyms. Every later feature (plans, members, fees, attendance) belongs to a gym and is used by its staff, and every API route except `/api/ping` and health is already locked. A gym owner has to be able to create an account, set up their gym, and come back signed in.

## 2. Goal
A gym owner opens spotr, signs up, fills in their gym's details (name, address, UPI ID, timings), and lands on an owner dashboard home for that gym. They can close the tab, come back later still signed in, and sign out.

## 3. Scope
**In:**
- Owner sign-up with name, email, phone, password
- Sign in with email and password; stay signed in (access + refresh token); sign out (this device)
- Signed in on several devices at once
- Gym setup right after sign-up: name, short link name (slug), address, city, UPI ID, contact phone, opening hours
- Edit gym details later (settings page)
- `GET /api/app/me` (staff + gym) for the dashboard
- Owner dashboard shell: a home with the gym's name and link, the UPI nudge and a "what's next" note (grill Q12), and the full nav layout, with sections from later PRDs shown **disabled** (grill Q7)
- (Local database is already set up: SQL Server 2022, database and login `spotr`; Docker isn't possible on this machine)

**Out (not in this PRD):**
- Member login (PRD-004), trainers and staff invites (PRD-006), public gym page (PRD-007), forgot password (PRD-008)
- Gym logo and photo upload
- Email or phone verification
- Rate limiting, terms and privacy, sign out everywhere, stolen-token detection
- More than one gym per owner (chains) (grill Q3)
- Batches / special timings such as ladies' batches: later, as batches on plans (grill Q5)
- Hindi or other languages: English only for now (grill Q9)
- GSTIN, gym type, member count at setup (grill Q10)
- Billing spotr's own subscription to the owner

## 4. User stories
- As a gym owner, I want to sign up and set up my gym in a couple of minutes, so that I can start adding members today.
- As an owner, I want to stay signed in on my front-desk laptop and my phone, so that I don't type a password every time.
- As an owner, I want my gym's UPI ID saved once, so that every fee link later pays straight to me.
- As an owner, I want to fix my gym's details later, so that a typo isn't permanent.

## 5. Requirements
1. **Sign up** is open self-serve: anyone can create an owner account, no invite code (grill Q8). It takes `name` (1–50 chars, trimmed), `email` (valid, stored lowercase, unique case-insensitively), `phone` (required; Indian mobile: 10 digits starting 6–9 after a fixed +91, stored E.164 like `+919876543210`; a contact detail only, owners never sign in with it, grill Q2a) and `password` (8–72 chars). A live checklist under the password ticks "at least 8 characters" and "72 characters or fewer".
2. Duplicate email returns `409` "an account with this email already exists". Duplicate staff phone returns `409` "this number is already on another account".
3. Passwords are BCrypt-hashed via Spring Security's `PasswordEncoder`; never stored or logged in plain text.
4. Sign-up signs the owner in immediately and sends them to gym setup.
5. **Sign in** with a wrong email or wrong password returns the same `401` "email or password is wrong".
6. Tokens: access token (JWT, 15 minutes, carries staff id, gym id and role) in memory; refresh token (random, 30 days) stored hashed in the DB, rotated on every refresh, sent only as an `HttpOnly`, `SameSite=Strict`, `Secure` (outside localhost) cookie with `Path=/api/auth`. Several devices may be signed in at once; sign-out revokes only the current device's token.
7. JWTs are issued and checked with Spring's resource-server starter (Nimbus); in Spring Boot 4 it's named `spring-boot-starter-security-oauth2-resource-server` (build plan D1).
8. **Gym setup** (one gym per owner):
   - `name` (2–60 chars)
   - `slug` (3–40 chars, lowercase letters, digits, hyphens; unique; suggested from the name, editable **during setup only**, then locked, grill Q14), used later for `/g/<slug>` (grill Q6)
   - `address`: line (required), area (optional), city (required), 6-digit PIN code (required, first digit 1–9); no state field (grill Q13)
   - `upiId` (format `name@handle`, e.g. `irongym@okaxis`), **optional**; can be added later in settings. Until it's set, the dashboard shows a nudge "add your UPI ID to collect fees", and fee links (PRD-003) can't be created (grill Q4)
   - `contactPhone` (Indian mobile, defaults to the owner's phone)
   - `openingHours`: per weekday, open/closed plus one or two time ranges (e.g. 5:30–11:00, 16:00–22:00)
   - timezone fixed to `Asia/Kolkata`
9. Until gym setup is complete, every dashboard route sends the owner back to setup.
10. `GET /api/app/me` returns `{ staff: { id, name, email, phone, role }, gym: { id, name, slug, ... } | null }`.
11. `PUT /api/app/gym` updates gym details (owner only). The **slug is locked after setup**: a request that tries to change the slug returns `400` "your gym link can't be changed". Changes go through spotr support, done by hand in the database for now (grill Q14).
12. Validation errors return `ProblemDetail` with per-field `errors`; the web form shows each error under its field.

## 6. Acceptance criteria
- [ ] `./mvnw test` passes against the local SQL Server, including `contextLoads` and the new V2 migration.
- [ ] Sign up → gym setup screen. Complete setup → dashboard home showing the gym's name, its `/g/<slug>` link marked "page coming soon", and the "what's next" note.
- [ ] Duplicate email (any letter case) or duplicate phone → the right error under the field; no account created.
- [ ] Password checklist ticks live; 7 characters is rejected by both the form and the API.
- [ ] Wrong password or unknown email → the same message.
- [ ] Reload while signed in → still signed in. Expired access token → silent refresh. Reused rotated refresh token → `401`.
- [ ] Signed in on two browsers; sign out in one → the other stays signed in.
- [ ] Skipping gym setup by typing `/app` → redirected back to setup.
- [ ] Invalid UPI ID, PIN code or slug → error under the field. Taken slug → "this link is taken".
- [ ] Setup can be finished with no UPI ID; the dashboard then shows the "add your UPI ID" nudge, which disappears once it's saved in settings.
- [ ] Edit gym details in settings → saved and shown on the dashboard. The gym link is read-only there; an API request that changes the slug → `400`.
- [ ] Nav shows home, members, fees, check-ins and more at 375px (bottom nav) and 1280px (sidebar); members, fees and check-ins are disabled with a "soon" label and do nothing when clicked or tapped.
- [ ] Tenancy: owner of gym A calling `PUT /api/app/gym` can only ever change gym A (gym id comes from the token).
- [ ] No plain-text passwords or refresh tokens in the database.
- [ ] Unit tests: password rules, phone normalisation, slug rules, UPI ID format, opening-hours validation, token rotation.

## 7. UI notes
Follows [THEME.md](../THEME.md).
- **/signup:** wordmark, "set up your gym on spotr", fields name · email · phone (+91 prefix) · password (show/hide, live checklist), primary "next", link "already on spotr? sign in".
- **/signin:** wordmark, "welcome back", email · password, primary "sign in".
- **/setup:** one screen, sections "your gym" (name, link `spotr.app/g/<slug>` with live availability), "where" (address, area, city, PIN), "payments" (UPI ID, optional, with helper "fees from members go straight to this UPI ID. you can add it later."), "timings" (weekday rows with open/closed toggle and time ranges, "copy to all days"). Primary "open my dashboard".
- **/app (dashboard shell):** sidebar at ≥1024px, bottom nav below: home · members · fees · check-ins · more (settings lives under "more"). The full layout is built now; members, fees and check-ins are **disabled** until their PRDs ship: dimmed (`text-faint`), not clickable, `aria-disabled="true"`, with a small "soon" label so it isn't only colour (grill Q7). **Home** (grill Q12): heading with the gym's name; its public link `/g/<slug>` with a "page coming soon" tag; the "add your UPI ID to collect fees" nudge (link to settings) while the UPI ID is missing; a muted "what's next" note: "members, plans and fees are on the way." No "add your first plan" action until PRD-002.
- **/app/settings/gym:** the same fields as setup, "save changes", except the gym link, which is shown read-only with "to change your link, contact spotr support" (grill Q14).
- On /setup, the link field's helper text says "pick carefully, you can't change this later."
- States: spinners on submit, field errors under fields, general error line above the button.

## 8. API and data notes
Follows [ARCHITECTURE.md](../ARCHITECTURE.md) §4.

**Endpoints**
| Method | Path | Body | Success |
|---|---|---|---|
| POST | `/api/auth/staff/signup` | `{ name, email, phone, password }` | `201` `{ accessToken, staff }` + refresh cookie |
| POST | `/api/auth/staff/signin` | `{ email, password }` | `200` same shape + refresh cookie |
| POST | `/api/auth/staff/refresh` | — (cookie) | `200` same shape + new cookie |
| POST | `/api/auth/staff/logout` | — (cookie) | `204`, clears cookie |
| GET | `/api/app/me` | — | `200` `{ staff, gym }` |
| POST | `/api/app/gym` | gym fields | `201` gym (only when the owner has none) |
| PUT | `/api/app/gym` | gym fields | `200` gym |
| GET | `/api/app/gym/slug-available?slug=` | — | `200` `{ available }` |

**Migration `V2__staff_gyms_tokens.sql`** (SQL Server types per ARCHITECTURE.md §4)
- `gyms`: `id`, `name NVARCHAR(60)`, `slug NVARCHAR(40)` unique, `address_line NVARCHAR(120) NOT NULL`, `area NVARCHAR(80) NULL`, `city NVARCHAR(60) NOT NULL`, `pincode CHAR(6) NOT NULL`, `upi_id`, `contact_phone`, `timezone DEFAULT 'Asia/Kolkata'`, `opening_hours NVARCHAR(MAX)` with `ISJSON` check, `created_at`, `updated_at`, `version`.
- `staff`: `id`, `gym_id NULL → gyms` (null until setup), `name NVARCHAR(50)`, `email NVARCHAR(254)` unique (stored lowercase; collation is case-insensitive), `phone NVARCHAR(16)` unique, `password_hash`, `role NVARCHAR(20)` with check (`OWNER`), `created_at`, `updated_at`.
- `staff_refresh_tokens`: `id`, `staff_id → staff ON DELETE CASCADE`, `token_hash CHAR(64)` unique, `expires_at`, `revoked_at`, `created_at`.

**Backend packages:** `auth/` (staff auth, JWT, refresh tokens), `staff/`, `gym/`.
**Frontend:** `features/auth/`, `features/gym/`, dashboard shell in `features/app-shell/`; `lib/api.ts` gains the Bearer header and refresh-once-on-401.
**Hosting constraint:** web app and API always share one site (needed by the `SameSite=Strict` cookie).

---

## 9. Grill log

Grilled one question at a time (user's preference), starting 2026-12-24.

| # | Question | Answer (user's words) | Changed |
|---|---|---|---|
| Q1 | Reuse the SplitFr auth design (HttpOnly `SameSite=Strict` refresh cookie, 15 min access / 30 days refresh, 8–72 password with live checklist, several devices with this-device sign-out, Spring resource-server JWT)? | "yes keep login same as splitFR" | §5.1, §5.6, §5.7 confirmed |
| Q2 | Owner's phone at sign-up: A) required, B) optional? | "optional or else we can make role based access owner and members and for both roles mobile is required so members will get otp" | §5.1 (resolved in Q2a) |
| Q2a | Which meaning: A) phone required for both roles, owner signs in with email + password and phone is stored as a detail, members sign in with phone + OTP; B) optional for owner; C) everyone on phone + OTP? | "phone is kept for owner as detail and for members as otp" | A: §5.1 (owner phone required, stored as contact detail, not used to sign in); members' OTP login stays in PRD-004 |
| Q3 | One gym per owner for now, multi-branch later? | "yes for now 1" | §3 Out, §5.8 confirmed |
| Q4 | UPI ID at setup: A) optional with a dashboard nudge until added, B) required? | "optional ca be added later" | A: §5.8, §6, §7 |
| Q5 | Opening hours: open/closed per weekday with up to two time ranges; batches (e.g. ladies' timings) later as plan batches? | "yes" | §5.8 confirmed, §3 Out |
| Q6 | Public gym link at `<domain>/g/<slug>`, slug suggested from the gym name and editable, domain decided later? | "yes" | §5.8, §7 confirmed |
| Q7 | Dashboard nav: A) only built sections, B) all sections with unbuilt ones "coming soon"? | "build layout for now with unbilt buttons disaled" | B (as disabled items): §3, §7, §6 |
| Q8 | Who can sign up: A) open self-serve, B) invite-only beta with codes? | "self serve" | A: §5.1 (no invite code) |
| Q9 | Language: A) English only for now, B) English + Hindi from day one? | "english only for now" | A: §3 Out |
| Q10 | Extra setup fields (GSTIN, gym type, member count)? | "keep setup to the listed fields" | §5.8 confirmed; GSTIN, gym type, member count added to §3 Out |
| Q11 | Owner phone unique across owner accounts (duplicate → "this number is already on another account")? | "yes unique" | §5.2 confirmed |
| Q12 | Dashboard home: gym name + public link ("page coming soon"), UPI nudge if missing, "what's next" note; drop "add your first plan" until PRD-002? | "yes use this home" | §2, §3, §7 |
| Q13 | Address: A) line, city, PIN required, area optional, no state; B) all required + state; C) only city required? | "line, city and pin required, no state" | A: §5.8 (area optional), §8 |
| Q14 | Changing the gym link later: A) allowed in settings with a warning, B) locked after setup, changes only through support? | "b" | B: §5.8, §5.11, §6, §7 |

**Open questions:** none. Grill complete on 2026-12-24.

---

## 10. Build plan

Written 2026-12-24 after reading this PRD (all 15 grill answers), ARCHITECTURE.md, THEME.md and SYSTEM_DESIGN.md. **Waiting for the user's explicit yes. No code before that.**

### Decisions this plan makes (please confirm with your yes)
| # | Decision | Why |
|---|---|---|
| D1 | JWT starter is `spring-boot-starter-security-oauth2-resource-server` | Spring Boot 4's name for the starter approved in Q1 (checked on start.spring.io) |
| D2 | Access tokens are signed with HS256 and a random 256-bit secret `JWT_SECRET`, generated into `spotr-api/.env.local`; no default in code | One server signs and checks its own tokens; secret never committed |
| D3 | Access token claims: `sub` = staff id, `role`, `scope=staff`, and `gymId` once the gym exists. After creating the gym, the web app calls `/refresh` to get a token that carries `gymId` | ARCHITECTURE.md says the gym comes from the token; a new owner has no gym at sign-up |
| D4 | Refresh cookie is always `Secure` (browsers treat `localhost` as secure); if the browser check fails, add a `COOKIE_SECURE` setting for local dev only | Fewer settings; the browser walk-through proves it |
| D5 | Opening-hour ranges sit within one day (start < end, no overlap, max 2); a 24-hour gym enters 00:00–23:59 | Keeps validation simple; overnight ranges can come with batches later |
| D6 | Add `lucide-react` for nav icons | THEME.md names Lucide as the one icon library, added with the first feature that needs icons |
| D7 | The foundation's ping page at `/` is replaced: `/` now sends you to `/app` (signed in) or `/signin`. `GET /api/ping` stays on the backend | The ping page was a wiring check; the real app takes over |
| D8 | No frontend unit tests in this PRD (no test runner installed; adding Vitest needs a separate OK). Frontend is checked by build, lint and a browser walk-through | Avoids a new dependency the PRD didn't ask for |

### Reuses (already in SYSTEM_DESIGN.md)
- `lib/api.ts` `api()`: extended with the Bearer token and refresh-once-on-401, not replaced
- `config.SecurityConfig`: extended with the JWT resource server and route rules
- Theme tokens in `index.css`; `QueryClientProvider` and router in `App.tsx`
- SQL Server database `spotr`, Flyway (V1 exists, this adds V2)

### New (added to SYSTEM_DESIGN.md as `planned`)
- **Backend:** `common.ApiExceptionHandler`, `common.ConflictException`, `common.PhoneNumbers`; `staff.Staff`, `staff.StaffRepository`, `staff.MeController`; `auth.JwtService`, `auth.RefreshToken`, `auth.RefreshTokenRepository`, `auth.RefreshTokenService`, `auth.StaffAuthService`, `auth.StaffAuthController`; `gym.Gym`, `gym.GymRepository`, `gym.OpeningHours`, `gym.GymService`, `gym.GymController`; DTO records per controller
- **Database:** migration V2; tables `gyms`, `staff`, `staff_refresh_tokens` with their unique indexes
- **Frontend:** `features/auth/` (AuthProvider + `useAuth`, `SignInPage`, `SignUpPage`, `PasswordChecklist`, route guards), `features/gym/` (`GymForm` used by both `SetupPage` and `GymSettingsPage`, `OpeningHoursEditor`, `useSlugAvailable`), `features/app-shell/` (`AppShell`, `NavItems` for sidebar + bottom nav, `DashboardHome`), `components/` (`TextField`, `Button`, `Wordmark`, shared by auth and gym forms)

### Steps

Every step updates **EXPLAIN.md** (plain-language explanation + build-log entry) and **SYSTEM_DESIGN.md** (rows `planned` → `live`) in the same change.

**Backend**
1. **Dependencies and settings.** Add the resource-server starter (D1); generate `JWT_SECRET` into `.env.local` (D2); add `spotr.auth.access-ttl=15m` and `spotr.auth.refresh-ttl=30d` to `application.yml`.
   → verify: `./mvnw -DskipTests package` builds.
2. **Migration V2** `V2__staff_gyms_tokens.sql`: `gyms`, `staff`, `staff_refresh_tokens` exactly as in §8, SQL Server types per ARCHITECTURE.md §4, unique indexes on `staff.email`, `staff.phone`, `gyms.slug`, `staff_refresh_tokens.token_hash`, index on `staff_refresh_tokens.staff_id` and `staff.gym_id`.
   → verify: `./mvnw test` runs V2 on the local SQL Server; `sqlcmd` lists the three tables and indexes.
3. **Shared error handling and phone rules** (`common/`): one `@RestControllerAdvice` turning validation errors into `ProblemDetail` with a per-field `errors` map and `ConflictException` into `409`; `PhoneNumbers.normalize()` (strips spaces/dashes, checks 10 digits starting 6–9, returns `+91…`).
   → verify: unit tests for phone normalisation (valid, spaced, too short, starts with 5, already +91).
4. **Staff accounts and sign-up/sign-in** (`staff/`, `auth/`): `Staff` entity and repository; `StaffAuthService.signup` (validate, lowercase email, BCrypt hash, 409 on duplicate email or phone) and `signin` (same 401 for wrong email or password); `JwtService` issues 15-minute tokens (D3).
   → verify: unit tests for password rules (7 / 8 / 72 / 73 chars); integration tests: sign-up returns `201` + token + cookie; duplicate email in other letter case → `409`; duplicate phone → `409`; wrong password and unknown email return the identical `401` body.
5. **Refresh tokens** (`auth/`): random 32-byte token, stored as SHA-256 hash, 30-day expiry, rotated on every `/refresh`, revoked on `/logout`; cookie `HttpOnly; Secure; SameSite=Strict; Path=/api/auth` (D4).
   → verify: integration tests: refresh returns a new token and cookie; the old one now gives `401`; logout on device A leaves device B's token working; database rows hold only hashes.
6. **Security rules**: `/api/auth/**`, `/api/ping`, `/actuator/health` open; `/api/app/**` needs a valid staff token; gym id is read only from the token.
   → verify: integration tests: `/api/app/me` without a token → `401`; with a token → `200`.
7. **Gym setup and settings** (`gym/`, `staff/MeController`): `POST /api/app/gym` (once per owner, else `409`), `PUT /api/app/gym` (owner only, slug change → `400` "your gym link can't be changed"), `GET /api/app/gym/slug-available`, `GET /api/app/me`; validation for name, slug, address (line/city/PIN required, area optional), optional UPI ID (`name@handle`), contact phone (defaults to owner's), opening hours (D5).
   → verify: unit tests for slug rules, UPI format, PIN, opening hours (overlap, >2 ranges, start ≥ end); integration tests: create → `/me` shows gym; second create → `409`; slug change → `400`; **tenancy**: two owners, owner A's `PUT` only ever changes gym A.

**Frontend**
8. **Auth plumbing**: `AuthProvider` keeps the access token in memory and calls `/refresh` on load; `api()` adds `Authorization: Bearer` and retries once after a refresh on `401`; route guards: signed out → `/signin`, no gym → `/setup`, gym → away from `/setup`, `/` redirects (D7).
   → verify: build + lint; browser: reload keeps you signed in; `/app` without a gym lands on `/setup`.
9. **Sign-up and sign-in pages** with shared `TextField`, `Button`, `Wordmark`; +91 phone field; password show/hide and live `PasswordChecklist`; field errors from `ProblemDetail`.
   → verify: browser at 375px and 1280px: checklist ticks live; duplicate email shows under the field; wrong password shows the general message.
10. **Gym setup and settings** with one `GymForm` (slug editable with live availability during setup, read-only with the support note in settings), `OpeningHoursEditor` with "copy to all days", optional UPI ID with helper text.
    → verify: browser: finish setup without UPI → dashboard; invalid PIN/UPI/slug show under fields; taken slug → "this link is taken"; edit in settings saves.
11. **Dashboard shell and home** (D6): sidebar ≥1024px, bottom nav below; home · members · fees · check-ins · more; members, fees, check-ins disabled (`aria-disabled`, dimmed, "soon"); home shows gym name, `/g/<slug>` with "page coming soon", the UPI nudge while missing, and "members, plans and fees are on the way."
    → verify: browser at 375px and 1280px: disabled items do nothing; nudge disappears after adding UPI in settings.

**Finish**
12. Full check: `./mvnw test`, `npm run build`, `npm run lint`; walk every acceptance criterion in §6 in the browser; `sqlcmd` confirms passwords are BCrypt (`$2…`) and refresh tokens are 64-char hashes; EXPLAIN.md and SYSTEM_DESIGN.md match the code. Then Build notes (§11).

### Skipped (and why)
- Frontend unit tests (D8).
- Testing "two devices" in two real browsers: covered by the API integration test in step 5, because the preview pane shares one cookie jar.
- Everything in §3 Out.

**Approved by user on:** 2026-12-24 ("Yes, approve")

## 11. Build notes

Built 2026-12-24 on branch `chore/foundation` (nothing committed yet).

**Checks run**
- `./mvnw test`: **28 tests, 0 failures**, against the local SQL Server (unit: phone, password, slug/PIN/UPI, opening hours; integration: auth flow, refresh rotation, two devices, hashes only, gym setup/settings, locked slug, gym A vs gym B tenancy). Tables are empty afterwards.
- `npm run build` and `npm run lint` (oxlint, exit 0) pass.
- Browser walk-through at 375px and 1280px covering every §6 criterion that has a screen (list in EXPLAIN.md build log step 11). The browser test account was deleted afterwards.

**§6 acceptance criteria:** all met. "Expired access token → silent refresh" was checked by swapping in a broken token, not by waiting 15 minutes. "Signed in on two browsers" is covered by the API test only (plan: Skipped).

**Small differences from the plan (no behaviour change):**
- The plan listed `common.ConflictException`. One `common.ApiException` (with `badRequest`/`unauthorized`/`notFound`/`conflict`) covers every expected error instead, so there's one class, not four.
- Added small pieces the plan's steps needed but didn't name: `@IndianMobile` (request check), `AuthDtos`/`GymDtos` (request/response records), `AuthLayout`, `PasswordField`, `MorePage` (where settings and sign-out live, per §7 "settings lives under more"), `AppRoutes`, `lib/validation.ts`, `lib/useDebouncedValue.ts`. All are in SYSTEM_DESIGN.md.
- `hibernate.use_nationalized_character_data: true` added so Java strings map to the migration's `NVARCHAR` columns.
- `/api/app/**` now answers `401` (not `403`) without a token, from Spring's JWT checker.

**Known limits**
- If two tabs refresh at exactly the same moment, one can lose its session (each refresh token works once). Rare; the user just signs in again.
- Gym settings has no "someone else edited this" message: a simultaneous edit is caught by `@Version` but shows the generic error.
- Running SQL by hand against `staff` needs `QUOTED_IDENTIFIER ON` (sqlcmd `-I`) because of the filtered index; the app's driver already does this.
