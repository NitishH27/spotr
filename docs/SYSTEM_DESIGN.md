# spotr system design and registry

**The catalogue of everything that already exists**: screens, components, hooks and helpers on the frontend; endpoints, services, repositories and entities on the backend; tables, migrations, stored procedures and other database objects.

**Rule (from [CLAUDE.md](../CLAUDE.md)):** before creating anything, look here first (then search the code to confirm). If something that does the job exists, **use it or extend it**; never create a second one. Every change that adds, renames or removes an item updates this file in the same change.

Status values: `live` (built and working), `planned` (in an Approved PRD, not built yet), `deprecated` (don't use; say what replaces it).

---

## 0. Planned (approved, not built yet)

Items move from here into the tables below, as `live`, once built and verified.

| PRD | Item | Kind |
|---|---|---|
| — | nothing planned right now | |

## 1. System overview

```
 Browser ──▶ spotr-web (React SPA, Vite)          :5173 in dev
               │  /api/*  (Vite proxy in dev; same site in prod)
               ▼
            spotr-api (Spring Boot 4, Java 21)     :8080
               │  JDBC (mssql-jdbc), Flyway migrations
               ▼
            SQL Server 2022 · database "spotr"    :1433
```

| Area | URL prefix (web) | API prefix | Who |
|---|---|---|---|
| Owner dashboard | `/app/...` | `/api/app/**` | staff (owner, trainer), gym-scoped |
| Member pages | `/me/...` | `/api/me/**` | members (phone + OTP) |
| Public gym page | `/g/<slug>` | `/api/public/**` | anyone |
| Auth | `/signin`, `/signup`, `/setup` | `/api/auth/**` | anyone / signing in |
| System | — | `/api/ping`, `/actuator/health` | anyone |

---

## 2. Frontend registry (`spotr-web/src`)

### 2.1 Routes and pages
| Route | Page component | File | Guard | Status | PRD |
|---|---|---|---|---|---|
| `/` | `RootRedirect` | `features/auth/guards.tsx` | — | live | PRD-001 |
| `/signin` | `SignInPage` | `features/auth/SignInPage.tsx` | `RequireSignedOut` | live | PRD-001 |
| `/signup` | `SignUpPage` | `features/auth/SignUpPage.tsx` | `RequireSignedOut` | live | PRD-001 |
| `/setup` | `SetupPage` (lazy) | `features/gym/SetupPage.tsx` | `RequireSignedIn gym="none"` | live | PRD-001 |
| `/app` | `DashboardHome` in `AppShell` (lazy) | `features/app-shell/DashboardHome.tsx` | `RequireSignedIn gym="required"` | live | PRD-001 |
| `/app/more` | `MorePage` | `features/app-shell/MorePage.tsx` | same | live | PRD-001 |
| `/app/settings/gym` | `GymSettingsPage` | `features/gym/GymSettingsPage.tsx` | same | live | PRD-001 |
| `/app/members?q=&status=&sort=` | `MembersPage` | `features/members/MembersPage.tsx` | same | live | PRD-002 |
| `/app/members/new` | `MemberNewPage` | `features/members/MemberNewPage.tsx` | same | live | PRD-002 |
| `/app/members/:id` | `MemberPage` | `features/members/MemberPage.tsx` | same | live | PRD-002 |
| `/app/members/:id/edit` | `MemberEditPage` | `features/members/MemberEditPage.tsx` | same | live | PRD-002 |
| `/app/plans` | `PlansPage` | `features/plans/PlansPage.tsx` | same | live | PRD-002 |
| `/app/plans/new`, `/app/plans/:id` | `PlanFormPage` | `features/plans/PlanFormPage.tsx` | same | live | PRD-002 |
| `/app/fees?tab=due\|collected\|renewals&month=` | `FeesPage` | `features/fees/FeesPage.tsx` | same | live | PRD-003 |
| `/me/signin` | `MemberSignInPage` (lazy `MemberArea`) | `features/member-area/MemberSignInPage.tsx` | member signed out | live | PRD-004 |
| `/me` | `MemberHomePage` | `features/member-area/MemberHomePage.tsx` | member signed in | live | PRD-004 |
| `/me/checkin?c=` | `CheckInPage` | `features/member-area/CheckInPage.tsx` | member signed in (else sign-in with `next`) | live | PRD-005 |
| `/app/checkins?tab=today\|inactive\|poster&days=` | `CheckInsPage` | `features/attendance/CheckInsPage.tsx` | owner | live | PRD-005 |
| `/app/trainers` | `TrainersPage` | `features/trainers/TrainersPage.tsx` | owner (more → trainers) | live | PRD-006 |
| `/join/:token` | `JoinPage` | `features/trainers/JoinPage.tsx` | public, outside the guards | live | PRD-006 |
| `/g/:slug` | `PublicGymPage` | `features/public-page/PublicGymPage.tsx` | public, outside the guards | live | PRD-007 |
| `/app/leads?status=OPEN\|JOINED\|LOST\|ALL` | `LeadsPage` | `features/leads/LeadsPage.tsx` | owner (more → trial requests) | live | PRD-007 |
| `/app/members/new?name=&phone=&lead=` | `MemberNewPage` (prefill, marks the request joined) | `features/members/MemberNewPage.tsx` | owner | live | PRD-007 |
| `/app` (trainer) | `TrainerHome` (my clients) instead of `DashboardHome` | `features/app-shell/TrainerHome.tsx` | staff, role TRAINER | live | PRD-006 |
| `*` | redirect to `/` | `App.tsx` | — | live | PRD-001 |
| ~~`/`~~ | ~~`Home` (ping page)~~ | ~~`pages/Home.tsx`~~ | | removed (D7) | foundation |

### 2.2 Shared components (`components/`, used by 2+ features)
| Component | Props | File | Status | Notes |
|---|---|---|---|---|
| `Wordmark` | `size?: 'lg' \| 'sm'` | `components/Wordmark.tsx` | live | `spotr.` with lime dot |
| `Button` | button props + `variant?: 'primary' \| 'secondary' \| 'ghost' \| 'danger'`, `loading?` | `components/Button.tsx` | live | 44px; spinner + disabled while loading; type defaults to `button` |
| `TextField` | input props + `label`, `error?`, `helper?`, `prefix?`, `suffix?` | `components/TextField.tsx` | live | label above, error/helper below, `aria-describedby`; 16px text |
| `SelectField` | select props + `label`, `error?`, `helper?` | `components/SelectField.tsx` | live | dropdown with the `TextField` layout |
| `ThemeSwitch` | none | `components/ThemeSwitch.tsx` | live | "appearance: system · light · dark"; on the more page and the member page (PRD-009) |
| `ColourSettings` | `value`, `fallback`, `saving`, `saved`, `error`, `resetLabel`, `onSave` | `components/ColourSettings.tsx` | live | free picker, suggestions, light/dark preview (PRD-010); gym settings, more page, member page |
| `QrImage` (was `UpiQr`) | `link`, `label` | `components/QrImage.tsx` | live | QR (black on white) via `qrcode`; **use for any QR** (UPI, check-in poster) |

### 2.3 Feature components (`features/<feature>/`)
| Feature | Component | File | Status | Notes |
|---|---|---|---|---|
| auth | `AuthProvider` | `features/auth/AuthProvider.tsx` | live | restores session once per load; `useAuth()` in `useAuth.ts` |
| auth | `RootRedirect`, `RequireSignedOut`, `RequireSignedIn({ gym })`, `FullPageSpinner` | `features/auth/guards.tsx` | live | **use these for any new protected route** |
| auth | `AuthLayout` | `features/auth/AuthLayout.tsx` | live | wordmark + title column |
| auth | `PasswordField` | `features/auth/PasswordField.tsx` | live | `TextField` + show/hide |
| auth | `PasswordChecklist` | `features/auth/PasswordChecklist.tsx` | live | 8–72 rules, icon + text |
| gym | `GymForm` | `features/gym/GymForm.tsx` | live | one form, `mode: 'setup' \| 'settings'` |
| gym | `OpeningHoursEditor` | `features/gym/OpeningHoursEditor.tsx` | live | per-day switch, 1–2 ranges, copy monday to all |
| app-shell | `AppShell` | `features/app-shell/AppShell.tsx` | live | sidebar ≥1024px, bottom nav below |
| app-shell | `NavItems` | `features/app-shell/NavItems.tsx` | live | unbuilt sections: `aria-disabled` + "soon"; give an item a `to` when its PRD ships |
| app-shell | `AppRoutes` | `features/app-shell/AppRoutes.tsx` | live | all `/app/...` routes; add new dashboard pages here |
| app-shell | `DashboardHome` | `features/app-shell/DashboardHome.tsx` | live | + member count cards linking to filtered lists (PRD-002) |
| members | `StatusBadge` | `features/members/StatusBadge.tsx` | live | **use for any member status**: word + colour |
| members | `MembershipFields` | `features/members/MembershipFields.tsx` | live | plan + start date + "ends … · ₹…" preview; reuse wherever a plan is started |
| members | `MemberDetailsFields` (+ `memberForm.ts`: `EMPTY_DETAILS`, `detailsFrom`, `checkDetails`, `detailsBody`) | `features/members/` | live | shared by add and edit |
| members | `PaymentPanel` (+ `MoneyLine`) | `features/members/PaymentPanel.tsx` | live | money line, record payment, QR, remind, void (PRD-003) |
| members | `memberForm.ts`: `emptyMembership`, `totalDue`, `buildMembership` | `features/members/memberForm.ts` | live | plan + fee/discount/payment form → API body |
| member-area | `MemberAuthProvider` (+ `useMemberAuth`), `MemberArea` | `features/member-area/` | live | members' own session; **use for any /me page** |
| members | `PtSection` (+ `SellForm`) | `features/members/PtSection.tsx` | live | PT packages on the member page: log, remove today's, sell (owner) (PRD-006) |
| public-page | `PublicGymPage` (+ `GymPage`, `TrialForm` with honeypot) | `features/public-page/` | live | the gym's shop window (PRD-007) |
| leads | `LeadsPage` (+ `LeadRow`) | `features/leads/` | live | trial requests, status, call/WhatsApp, add as member (PRD-007) |
| app-shell | `MorePage` + `MyShifts`; `NavItems` hides `ownerOnly` items | `features/app-shell/` | live | role-aware more page and nav (PRD-006) |
| gym | `OpeningHoursEditor` | `features/gym/OpeningHoursEditor.tsx` | live | **reused for trainer shifts** (PRD-006); switch knob fixed (`left-0`) |

### 2.4 Data hooks (TanStack Query)
| Hook | Query key | Calls | File | Status |
|---|---|---|---|---|
| `useMe(enabled?)` | `['me']` | `GET /api/app/me` | `features/auth/api.ts` | live |
| `useSignup` | mutation | `POST /api/auth/staff/signup` | `features/auth/api.ts` | live |
| `useSignin` | mutation | `POST /api/auth/staff/signin` | `features/auth/api.ts` | live |
| `logout()` | plain function | `POST /api/auth/staff/logout` | `features/auth/api.ts` | live |
| `useCreateGym` | mutation → writes gym into `['me']` | `POST /api/app/gym` | `features/gym/api.ts` | live |
| `useUpdateGym` | mutation → writes gym into `['me']` | `PUT /api/app/gym` | `features/gym/api.ts` | live |
| `useSlugAvailable(slug, enabled)` | `['gym', 'slug-available', slug]` | `GET /api/app/gym/slug-available` | `features/gym/api.ts` | live |
| `usePlans(archived?)` | `['plans', { archived }]` | `GET /api/app/plans` | `features/plans/api.ts` | live |
| `useSavePlan(id?)`, `useSetPlanArchived()` | mutations → invalidate `['plans']` | `POST/PUT /api/app/plans`, `/archive`, `/restore` | `features/plans/api.ts` | live |
| `useMembers({ q, status, sort })` | `['members', 'list', filters]` (infinite) | `GET /api/app/members` | `features/members/api.ts` | live |
| `useMemberSummary()` | `['members', 'summary']` | `GET /api/app/members/summary` | `features/members/api.ts` | live |
| `useMember(id)` | `['members', id]` | `GET /api/app/members/{id}` | `features/members/api.ts` | live |
| `useCreateMember`, `useUpdateMember`, `useSetMemberArchived`, `useStartPlan`, `useRemoveMembership` | mutations → invalidate `['members']` | member endpoints | `features/members/api.ts` | live |
| `useRecordPayment(memberId)`, `useVoidPayment()` | mutations → invalidate `['members']`, `['fees']` | payment endpoints | `features/members/api.ts` | live |
| `useDues()` | `['fees', 'dues']` (infinite) | `GET /api/app/fees/dues` | `features/fees/api.ts` | live |
| `useFeeSummary(month?)`, `useMonthPayments(month)` | `['fees', 'summary', month]`, `['fees', 'payments', month]` | `GET /api/app/fees/summary`, `/fees/payments` | `features/fees/api.ts` | live |
| `useMemberHome(enabled)`; `requestCode`, `verifyCode`, `memberLogout` | `['member-home']` | `GET /api/me`; `/api/auth/member/*` | `features/member-area/api.ts` | live |
| `checkIn(code)` | — | `POST /api/me/checkins` | `features/member-area/api.ts` | live |
| `useToday()`, `useInactive(days)`, `useCheckinCode()`, `useNewCheckinCode()` | `['checkins', …]` | check-in endpoints | `features/attendance/api.ts` | live |
| `useStaffCheckIn(memberId)`, `useUndoCheckIn(memberId)` | mutations → invalidate members, fees, checkins | desk check-in endpoints | `features/members/api.ts` | live |
| `useIsOwner()` | (reads `['me']`) | `/api/app/me` | `features/auth/api.ts` | live |
| `useTrainers`, `useInviteTrainer`, `useSetTrainerActive`, `useSetShifts` | `['trainers']` | `/api/app/trainers…` | `features/trainers/api.ts` | live |
| `useMyTrainer`, `useMyClients` | `['trainers','me']`, `['pt','mine']` | `/api/app/trainers/me`, `/api/app/pt/mine` | `features/trainers/api.ts` | live |
| `useSellPt(memberId)`, `useLogPtSession`, `useDeletePtSession` | mutations → member detail; invalidate members, fees, checkins, pt | PT endpoints | `features/members/api.ts` | live |
| `inviteInfo(token)`, `acceptInvite(...)` (plain functions) | `['invite', token]` | public invite endpoints | `features/trainers/api.ts` | live |
| `usePublicGym(slug)`, `useRequestTrial(slug)` | `['public-gym', slug]` | `/api/public/gyms/{slug}`, `/trials` | `features/public-page/api.ts` | live |
| `useLeads(filter)`, `useLeadSummary`, `useSetLeadStatus` | `['leads', filter]`, `['leads','summary']` | `/api/app/leads…` | `features/leads/api.ts` | live |
| `useSaveGymColours`, `useSaveMyColours`, `useSaveMemberColours` | mutations → `['me']` / `['member-home']` | the 3 colour endpoints | `features/gym/api.ts`, `features/auth/api.ts`, `features/member-area/api.ts` | live |

### 2.5 Helpers (`lib/` and feature helpers)
| Function | Signature | Does | File | Status |
|---|---|---|---|---|
| `api` | `api<T>(path, init?) => Promise<T>` | fetch `/api{path}` with JSON + Bearer token; on 401 refreshes once and retries; throws `ApiError` | `lib/api.ts` | live |
| `realmOf(path)` | `'staff' \| 'member'` | which token/refresh a path uses (PRD-004); `setAccessToken`, `setOnSessionLost`, `refreshSession` take a realm (default staff) | `lib/api.ts` (+ test) | live |
| `ApiError` | `{ status, message, errors: Record<field, msg> }` | error from a `ProblemDetail` | `lib/api.ts` | live |
| `refreshSession` | `() => Promise<Session \| null>` | swap refresh cookie for a new access token; concurrent calls share one request | `lib/api.ts` | live |
| `setAccessToken`, `setOnSessionLost` | | in-memory token; callback when a refresh fails | `lib/api.ts` | live |
| `isIndianMobile`, `isEmail` | `(raw: string) => boolean` | same rules as the API | `lib/validation.ts` | live |
| `useDebouncedValue` | `(value, ms) => value` | value after it stops changing | `lib/useDebouncedValue.ts` | live |
| `hoursProblem`, `DEFAULT_HOURS`, `DAY_NAMES` | | opening-hours rules (mirror `OpeningHours.problem()`), default week | `features/gym/openingHours.ts` | live |
| `dayKeyOf`, `hoursText`, `openNow` | | weekday key of a date; "05:30–11:00" or "closed"; open right now in Kolkata time | `features/gym/openingHours.ts` (+ test) | live |
| `formatRupees`, `parseRupees`, `rupeesInput` | paise ↔ "₹1,200" | **the only way to show or read money** | `lib/money.ts` (+ tests) | live |
| `gymToday`, `addDays`, `addMonths`, `membershipEnd`, `daysBetween`, `formatDate`, `formatDuration`, `statusLabel` | ISO date strings | **the only way to do or show membership dates**; `membershipEnd` mirrors `MembershipDates.endDate` | `lib/dates.ts` (+ tests) | live |
| `upiAmount`, `upiLink` | paise → "600.00"; UPI deep link | **the only place UPI links are built** | `lib/upi.ts` (+ tests) | live |
| `whatsappLink`, `dueMessage`, `endingMessage`, `expiredMessage` | wa.me link + reminder texts | **the only place reminder wording lives** | `lib/whatsapp.ts` (+ tests) | live |
| `missYouMessage` | "we miss you" text | for inactive members | `lib/whatsapp.ts` (+ test) | live |
| `readTheme`, `saveTheme`, `resolveTheme`, `applyTheme`, `followSystemTheme` | | theme choice on this device (`localStorage["spotr-theme"]`), system follows the device live; `index.html` has the same rules inline to avoid a flash | `lib/theme.ts` (+ test) | live |
| `contrast`, `readableOn`, `onColour`, `accentOn` (button text, Q10), `fillFor` (one-tap fix, Q11), `suggestAccents`, `resolveColours`, `cssVars`, `PREVIEW`, `DEFAULT_PICK` | | colour maths and "which colours win" (PRD-010) | `lib/colours.ts` (+ test) | live |
| `useBrandColours(personal, gym)`, `setActiveColours` | | shows these colours while a screen is open | `lib/useBrandColours.ts`, `lib/theme.ts` | live |
| `trialMessage` | trial follow-up text | for trial requests (PRD-007) | `lib/whatsapp.ts` (+ test) | live |
| `readBody` | | JSON or undefined for an empty body; used by `api()` | `lib/api.ts` (+ test) | live |

### 2.6 Icons
`lucide-react` (only icon library). Used so far: `Printer`, `MessageCircle`, `QrCode`, `Search`, `Phone`, `Tag`, `House`, `Users`, `IndianRupee`, `ScanLine`, `Ellipsis`, `Eye`, `EyeOff`, `Check`, `Circle`, `LoaderCircle`, `Copy`, `Plus`, `X`, `Settings`, `LogOut`, `ChevronRight`, `Info`.

### 2.7 Design tokens (`index.css`, mirrors THEME.md)
| Group | Tokens | Status |
|---|---|---|
| Colours | `ink`, `surface`, `surface-2`, `line`, `text`, `text-muted`, `text-faint`, `fr` (lime fill), `on-fr`, `accent` (lime as text/icon/focus ring, PRD-009), `ok`, `warn`, `danger`, `info`; **dark and light values** from the master table in THEME.md §2; light = `:root[data-theme="light"]` overrides | live |
| Fonts | `font-display` (Outfit), `font-sans` (Work Sans) | live |
| Radius | `rounded-sm` 8, `rounded-md` 12, `rounded-lg` 16, `rounded-xl` 24 | live |
| Shadows | `shadow-border`, `shadow-border-hover`, `shadow-fr` (ring on lime fills, light only) | live |
| Easing | `--ease-enter`, `--ease-exit` | live |

---

## 3. Backend registry (`spotr-api`, package `com.spotr`)

### 3.1 Endpoints
| Method | Path | Controller.method | Auth | Status | PRD |
|---|---|---|---|---|---|
| GET | `/api/ping` | `web.PingController.ping` | public | live | foundation |
| GET | `/actuator/health` | Spring Actuator | public | live | foundation |
| POST | `/api/auth/staff/signup` | `auth.StaffAuthController.signup` | public | live | PRD-001 |
| POST | `/api/auth/staff/signin` | `auth.StaffAuthController.signin` | public | live | PRD-001 |
| POST | `/api/auth/staff/refresh` | `auth.StaffAuthController.refresh` | refresh cookie `spotr_rt` | live | PRD-001 |
| POST | `/api/auth/staff/logout` | `auth.StaffAuthController.logout` | refresh cookie | live | PRD-001 |
| GET | `/api/app/me` | `staff.MeController.me` | staff token | live | PRD-001 |
| POST | `/api/app/gym` | `gym.GymController.create` | owner token | live | PRD-001 |
| PUT | `/api/app/gym` | `gym.GymController.update` | owner token (gym from token) | live | PRD-001 |
| GET | `/api/app/gym/slug-available?slug=` | `gym.GymController.slugAvailable` | staff token | live | PRD-001 |
| GET | `/api/app/plans?archived=` | `plan.PlanController.list` | owner token | live | PRD-002 |
| POST | `/api/app/plans` | `plan.PlanController.create` | owner token | live | PRD-002 |
| PUT | `/api/app/plans/{id}` | `plan.PlanController.update` | owner token | live | PRD-002 |
| POST | `/api/app/plans/{id}/archive`, `/restore` | `plan.PlanController.archive/restore` | owner token | live | PRD-002 |
| GET | `/api/app/members?q=&status=&sort=&page=` | `member.MemberController.list` | owner token | live | PRD-002 |
| GET | `/api/app/members/summary` | `member.MemberController.summary` | owner token | live | PRD-002 |
| POST | `/api/app/members` | `member.MemberController.create` | owner token | live | PRD-002 |
| GET / PUT | `/api/app/members/{id}` | `member.MemberController.get/update` | owner token | live | PRD-002 |
| POST | `/api/app/members/{id}/archive`, `/restore` | `member.MemberController.archive/restore` | owner token | live | PRD-002 |
| POST | `/api/app/members/{id}/memberships` | `member.MemberController.startPlan` | owner token | live | PRD-002 |
| DELETE | `/api/app/members/{id}/memberships/{membershipId}` | `member.MemberController.removeMembership` | owner token | live | PRD-002 |
| POST | `/api/app/members/{memberId}/memberships/{membershipId}/payments` | `payment.PaymentController.record` | owner token | live | PRD-003 |
| POST | `/api/app/payments/{paymentId}/void` | `payment.PaymentController.voidPayment` | owner token | live | PRD-003 |
| GET | `/api/app/fees/dues?page=` | `payment.PaymentController.dues` | owner token | live | PRD-003 |
| GET | `/api/app/fees/summary?month=YYYY-MM` | `payment.PaymentController.summary` | owner token | live | PRD-003 |
| GET | `/api/app/fees/payments?month=YYYY-MM` | `payment.PaymentController.payments` | owner token | live | PRD-003 |
| POST | `/api/auth/member/otp` | `memberauth.MemberAuthController.requestCode` | public | live | PRD-004 |
| POST | `/api/auth/member/verify` | `memberauth.MemberAuthController.verify` | public | live | PRD-004 |
| POST | `/api/auth/member/refresh`, `/logout` | `memberauth.MemberAuthController.refresh/logout` | cookie `spotr_mrt` | live | PRD-004 |
| GET | `/api/me` | `member.MemberHomeController.home` | **member** token | live | PRD-004 |
| POST | `/api/me/checkins` | `attendance.AttendanceController.memberCheckIn` | **member** token | live | PRD-005 |
| POST / DELETE | `/api/app/members/{id}/checkins`, `…/checkins/today` | `attendance.AttendanceController.staffCheckIn/undoToday` | owner token | live | PRD-005 |
| GET | `/api/app/checkins/today`, `/checkins/inactive?days=`, `/checkins/code` | `attendance.AttendanceController.today/inactive/code` | owner token | live | PRD-005 |
| POST | `/api/app/gym/checkin-code` | `gym.GymController.regenerateCheckinCode` | owner token | live | PRD-005 |
| GET / POST | `/api/app/trainers`, `/api/app/trainers/invites` | `trainer.TrainerController.list/invite` | owner token | live | PRD-006 |
| POST / PUT | `/api/app/trainers/{id}/deactivate`, `/activate`, `/shifts` | `trainer.TrainerController` | owner token | live | PRD-006 |
| GET | `/api/app/trainers/me` | `trainer.TrainerController.me` | staff token | live | PRD-006 |
| GET | `/api/public/invites/{token}` | `trainer.TrainerController.inviteInfo` | public | live | PRD-006 |
| POST | `/api/auth/staff/accept-invite` | `auth.StaffAuthController.acceptInvite` | public (invite token) | live | PRD-006 |
| POST | `/api/app/members/{id}/pt-packages` | `pt.PtController.sell` | owner token | live | PRD-006 |
| POST / DELETE | `/api/app/pt-packages/{id}/sessions`, `/api/app/pt-sessions/{id}` | `pt.PtController.logSession/deleteSession` | owner or the package's trainer | live | PRD-006 |
| GET | `/api/app/pt/mine` | `pt.PtController.mine` | staff token | live | PRD-006 |
| GET | `/api/public/gyms/{slug}` | `lead.LeadController.publicPage` | public | live | PRD-007 |
| POST | `/api/public/gyms/{slug}/trials` | `lead.LeadController.requestTrial` | public (honeypot + daily limits) | live | PRD-007 |
| GET / PUT | `/api/app/leads?status=`, `/api/app/leads/summary`, `/api/app/leads/{id}/status` | `lead.LeadController` | owner token | live | PRD-007 |
| PUT | `/api/app/gym/colours` | `gym.GymController.colours` | owner token | live | PRD-010 |
| PUT | `/api/app/me/colours` | `staff.MeController.setColours` | staff token (self) | live | PRD-010 |
| PUT | `/api/me/colours` | `member.MemberHomeController.setColours` | member token (self) | live | PRD-010 |
| — | (PRD-006) member list/summary/detail, plans list, desk check-in/undo, today | now **owner or trainer** | staff token | live | PRD-006 |

### 3.2 Services
| Service | Public methods | Status | Notes |
|---|---|---|---|
| `auth.StaffAuthService` | `signup`, `signin`, `refresh`, `logout` | live | same 401 for wrong email/password |
| `auth.JwtService` | `issue(Staff)`; static `staffId(jwt)`, `gymId(jwt)`, `role(jwt)` | live | **use these to read the caller from a token** |
| `auth.RefreshTokenService` | `issue(staffId)`, `consume(raw)`, `revoke(raw)`, `ttl()` | live | SHA-256 hashes only; rotation |
| `gym.GymService` | `create(staffId, req)`, `update(gymId, req)`, `find(gymId)`, `slugAvailable(slug)` | live | gym id always from the token |
| `plan.PlanService` | `list`, `create`, `update`, `archive`, `restore`, `forNewMembership(gymId, planId)` | live | **use `forNewMembership` whenever something starts on a plan** |
| `member.MemberService` | `create`, `update`, `setArchived`, `startPlan`, `removeMembership`, `get`, `list`, `summary` | live | status always via `MemberRepository` SQL |
| `member.MembershipDates` (static) | `endDate(start, count, unit)`, `defaultStart(today, latestEnd)`, `startProblem(start, today, latestEnd)` | live | **the only place membership dates are calculated** |
| `payment.PaymentService` | `record`, `voidPayment`, `dues`, `summary(gymId, month)`, `monthPayments` | live | balance always computed (never stored) |
| `payment.PaymentRules` (static) | `check(amount, paidOn, balance, today)`, `checkAdjustments(price, fee, discount)` | live | **the only place payment rules live**; used by PaymentService and MemberService.addMembership |
| `memberauth.MemberAuthService` | `requestCode(phone, ip)`, `verify` (→ session or choices; any open code), `refresh`, `logout` | live | HMAC codes; limits per number+IP, per number, per IP, counted in `member_otps` |
| `memberauth.SmsSender` (interface) → `DevSmsSender` | `send(phone, message)` | live (dev) | **the only way to send SMS**; real provider = new implementation |
| `member.MemberService` (PRD-004 additions) | `signInChoices(phone)` (cross-gym, sign-in only), `activeMember(id)`, `home(gymId, memberId)` | live | |
| `plan.PlanService.currentPrice(gymId, planId)` | price if not archived | live | |
| `attendance.AttendanceService` | `memberCheckIn`, `staffCheckIn`, `undoToday`, `today`, `inactive(gymId, 7|14|30)` | live | one check-in per member per day |
| `trainer.TrainerService` | `invite`, `inviteInfo`, `accept`, `list`, `setActive`, `setShifts`, `trainer(gymId, id)`, `me` | live | invite tokens stored as SHA-256 |
| `pt.PtService` | `sell` (paid upfront), `logSession`, `deleteSession` (today only), `mine` | live | |
| `pt.PtReader` | `forMember(gymId, memberId)` | live | read-only; breaks the MemberService ↔ PtService loop |
| `lead.LeadService` | `publicPage`, `requestTrial(slug, req, ip)` (honeypot, 3/phone/gym, 10/IP per day), `list`, `setStatus`, `summary` | live | public page never shows UPI ID or check-in code |
| `member.MemberService` (review fix) | + `membershipOn(gymId, memberId, day)`, `membershipForUpdate` | live | check-in uses the running plan; payments lock the plan row |
| `gym.GymService` (PRD-007) | + `findBySlug` | live | returns the full `GymDto`; callers pick what to show |
| `gym.GymService` (PRD-010) | + `setColours(gymId, colours)` | live | |
| `member.MemberService` (PRD-010) | + `setColours(gymId, memberId, colours)` | live | |
| `auth.StaffAuthService` (PRD-006) | `startSession(staff)`; signin/refresh refuse turned-off staff | live | |
| `gym.GymService` (PRD-005) | `checkinCode`, `regenerateCheckinCode`, `gymIdForCheckinCode`, static `newCheckinCode` | live | the code never goes to members via GymDto |
| `member.MemberService` (PRD-005) | `member`, `latestMembership`, `inactive`; detail/home now carry `lastVisit`, `visitsThisMonth`, `checkedInToday` | live | |
| `member.MemberService` (PRD-003 additions) | `membershipOf(gymId, memberId, membershipId)`; `addMembership` takes fee/discount/payment; `removeMembership` blocks plans with payments | live | |

### 3.3 Repositories
| Repository | Entity | Custom methods | Status |
|---|---|---|---|
| `staff.StaffRepository` | `Staff` | `findByEmail`, `existsByEmail`, `existsByPhone` | live |
| `auth.RefreshTokenRepository` | `RefreshToken` | `findByTokenHash`, `revokeIfActive(hash, now)` (atomic) | live |
| `gym.GymRepository` | `Gym` | `existsBySlug` | live |
| `plan.PlanRepository` | `Plan` | `findByIdAndGymId`, `findAllByGymIdAndArchivedOrderByNameAsc`, `existsByGymIdAndNameAndArchivedFalse(AndIdNot)` | live |
| `member.MemberRepository` | `Member` | `findByIdAndGymId`, `findByGymIdAndPhone`; native: `findPage`, `countPage`, `summary`, `statusOf` (shared `CURRENT` status SQL) | live |
| `member.MembershipRepository` | `Membership` | `findAllByGymIdAndMemberIdOrderByEndDateDesc`, `findFirstBy…OrderByEndDateDesc`, `findByIdAndGymIdAndMemberId` | live |
| `payment.PaymentRepository` (public) | `Payment` | `findByIdAndGymId`, `findAllByGymIdAndMembershipIdIn…`, `existsByGymIdAndMembershipId`, JPQL `paidFor`; native `dues`, `dueTotals` (shared `DUES` SQL), `monthTotals`, `monthPayments` | live |
| `memberauth.MemberOtpRepository` | `MemberOtp` | `findFirstByPhoneAndRequestIpOrderByCreatedAtDesc`, `countByPhoneAndRequestIpAndCreatedAtAfter`, `countByPhoneAndCreatedAtAfter`, `countByRequestIpAndCreatedAtAfter`, open codes of a number (`findAllByPhoneAndConsumedAtIsNull…`), `useOneTryOnOpenCodes` | live |
| `memberauth.MemberRefreshTokenRepository` | `MemberRefreshToken` | `findByTokenHash`, `revokeIfActive` | live |
| `member.MemberRepository` (PRD-004) | `Member` | + `findAllByPhoneAndArchivedFalse` (**cross-gym; sign-in only**) | live |
| `member.MemberRepository` (PRD-005) | `Member` | status SQL split into `CURRENT_FROM` + `CURRENT`; native `inactive(gymId, today, since)` | live |
| `attendance.CheckInRepository` (public) | `CheckIn` | `findByGymIdAndMemberIdAndCheckedInOn`, `countBy…CheckedInOnBetween`, `findFirstBy…OrderByCheckedInOnDesc`; JPQL `forDay` | live |
| `gym.GymRepository` (PRD-005) | `Gym` | + `findByCheckinCode` | live |
| `trainer.TrainerInviteRepository` | `TrainerInvite` | `findByTokenHash`, pending by gym | live |
| `lead.LeadRepository` | `Lead` | `findByIdAndGymId`, `findTop200…StatusIn…Desc`, `countByGymIdAndStatus`, per-phone and per-IP daily counts | live |
| `member.MembershipRepository` (review fix) | `Membership` | + `findFirstBy…StartDateLessThanEqualAndEndDateGreaterThanEqual` (plan running on a day), `findForUpdateByIdAndGymIdAndMemberId` (row lock) | live |
| `memberauth.MemberOtpRepository` (review fix) | `MemberOtp` | + `useOneTry` (atomic `attempts + 1`) | live |
| `pt.PtPackageRepository` (review fix) | `PtPackage` | + `findForUpdateByIdAndGymId` (row lock) | live |
| `gym.GymRepository` (PRD-007) | `Gym` | + `findBySlug` | live |
| `pt.PtPackageRepository`, `pt.PtSessionRepository` (top-level files: Spring Data skips nested ones) | `PtPackage`, `PtSession` | by id+gym, by member, by trainer, count, `…PackageIdIn…` | live |
| `staff.StaffRepository` (PRD-006) | `Staff` | + `findByIdAndGymId`, `findAllByGymIdAndRoleOrderByNameAsc` | live |
| `payment.PaymentRepository.monthPayments` (PRD-006) | | LEFT JOINs memberships and PT packages (`PT · <trainer>`) | live |

### 3.4 Entities (JPA)
| Entity | Table | Status |
|---|---|---|
| `staff.Staff` (+ enum `Staff.Role`: `OWNER`) | `staff` | live |
| `auth.RefreshToken` | `staff_refresh_tokens` | live |
| `gym.Gym` (slug has no setter) | `gyms` | live |
| `plan.Plan` (+ enum `plan.DurationUnit`: `DAYS` ≤ 365, `MONTHS` ≤ 24) | `plans` | live |
| `member.Member` (+ enum `member.Gender`) | `members` | live |
| `member.Membership` (immutable; copies plan name/duration/price; computes end date) | `memberships` | live |
| `payment.Payment` (+ enum `payment.PaymentMethod`: `UPI`, `CASH`; only change: `markVoided`) | `payments` | live |
| `memberauth.MemberOtp` | `member_otps` | live |
| `memberauth.MemberRefreshToken` | `member_refresh_tokens` | live |
| `attendance.CheckIn` (+ enum `CheckInSource`: `MEMBER`, `STAFF`) | `check_ins` | live |
| `staff.Staff` (PRD-006) | role `TRAINER`, `active`, `shifts` (OpeningHours JSON) | live |
| `trainer.TrainerInvite` | `trainer_invites` | live |
| `lead.Lead` (+ enum `LeadStatus`: `NEW`, `CONTACTED`, `JOINED`, `LOST`) | `leads` | live |
| `common.Colours` (`@Embeddable` record) | 4 columns on `gyms`, `staff`, `members`; also the request/response body | live |
| `pt.PtPackage`, `pt.PtSession` | `pt_packages`, `pt_sessions` | live |
| `payment.Payment` (PRD-006) | + `ptPackageId`; `forPtPackage(...)` | live |
| `gym.Gym` (PRD-005) | + `checkinCode` | live |
| `gym.OpeningHours` (record, stored as JSON in `gyms.opening_hours`; `problem()`, `tidy()`) | — | live |

### 3.5 DTOs (records)
| DTO | Used by | Status |
|---|---|---|
| `staff.StaffDto` | auth responses, `/me` | live |
| `staff.MeController.MeResponse` | `GET /api/app/me` | live |
| `auth.AuthDtos.SignupRequest`, `SigninRequest`, `AuthResponse` | auth endpoints | live |
| `gym.GymDtos.GymRequest`, `GymDto`, `SlugAvailability` | gym endpoints, `/me` | live |
| `plan.PlanDtos.PlanRequest`, `PlanDto` | plan endpoints | live |
| `member.MemberDtos.MemberRequest`, `MembershipRequest`, `MembershipDto`, `MemberDetail`, `MemberRow`, `MemberPage`, `MemberSummary` | member endpoints | live |
| `payment.PaymentDtos.PaymentRequest`, `VoidRequest`, `PaymentDto`, `DueRow`, `DuePage`, `FeeSummary`, `PaymentRow` | payment and fees endpoints; `MembershipDto` now carries due/paid/balance/paymentStatus/payments | live |
| `memberauth.MemberAuthDtos.*`; `member.MemberDtos.MemberHome`, `SignInChoice`, `PaymentHistoryRow` | member sign-in, `/api/me` | live |
| `attendance.AttendanceDtos.*`; `member.MemberDtos.InactiveRow` | check-in endpoints | live |
| `trainer.TrainerDtos.*`, `pt.PtDtos.*`; `MemberDetail.ptPackages` | trainer and PT endpoints | live |
| `lead.LeadDtos.*` (`PublicGym`, `PublicPlan`, `TrialRequest`, `LeadDto`, `StatusRequest`, `LeadSummary`) | public page and leads | live |

### 3.6 Configuration and beans
| Class / bean | Does | Status |
|---|---|---|
| `config.SecurityConfig.securityFilterChain` | stateless; CSRF off; open `/api/ping`, `/actuator/health`, `/api/auth/**`; `/api/app/**` needs `SCOPE_staff`; JWT resource server | live |
| `config.SecurityConfig.passwordEncoder` | BCrypt | live |
| `config.SecurityConfig.jwtKey`, `jwtEncoder`, `jwtDecoder` | HS256 with `JWT_SECRET` (≥ 32 bytes) | live |
| `config.TimeConfig.clock` (bean), `TimeConfig.GYM_ZONE`, `TimeConfig.gymToday(clock)` | today's date in Asia/Kolkata; **use instead of `LocalDate.now()`** | live |
| `auth.JwtService.requireOwner(jwt)`, `requireGymId(jwt)` | 403 unless owner; the token's gym or 404 | live |
| `auth.JwtService.issueMember(memberId, gymId)`, `memberId(jwt)` | member access tokens (`scope=member`) | live |
| `auth.RefreshTokenService.newRawToken()`, `hash(raw)` (static) | shared by staff and member refresh tokens | live |
| `SecurityConfig`: `/api/me/**` → `SCOPE_member` | member pages need a member token | live |
| `config.SecurityConfig.corsConfigurationSource` | CORS for `spotr.cors.allowed-origins` (default `http://localhost:5173`), credentials allowed | live |

### 3.7 Shared helpers (`common/`)
| Class.method | Does | Status |
|---|---|---|
| `common.ApiException` (`badRequest`, `unauthorized`, `notFound`, `conflict`) | expected error with status + field | live |
| `common.ApiExceptionHandler` | all errors → `ProblemDetail` with `errors: { field: message }` | live |
| `common.PhoneNumbers.normalize`, `isValid` | Indian mobile → `+91XXXXXXXXXX` | live |
| `common.Money.rupees(minor)` | paise → "₹1,00,000" (Indian grouping) for messages | live |
| `common.PhoneNumbers.mask(e164)` | "+91*****43210" for logs | live |
| `common.Dates.shortDate(date)` | "14 feb" for messages | live |
| `@common.IndianMobile` | request-field check using `PhoneNumbers` | live |

### 3.8 Configuration properties
| Property | Env var | Default | Used for |
|---|---|---|---|
| `spring.datasource.url` | `DB_URL` | `jdbc:sqlserver://localhost:1433;databaseName=spotr;encrypt=true;trustServerCertificate=true` | database |
| `spring.datasource.username` | `DB_USER` | `spotr` | database |
| `spring.datasource.password` | `DB_PASSWORD` | (from `.env.local`) | database |
| `spotr.cors.allowed-origins` | `CORS_ORIGINS` | `http://localhost:5173` | CORS |
| `server.port` | `PORT` | `8080` | API port |
| `server.forward-headers-strategy` | — | `native` | visitor IP from `X-Forwarded-For`, trusted only from a private-network proxy (per-IP limits) |
| `spotr.auth.jwt-secret` | `JWT_SECRET` | none (required; in `.env.local`) | signing access tokens |
| `spotr.auth.access-ttl` | — | `15m` | access token life |
| `spotr.auth.refresh-ttl` | — | `30d` | refresh token / cookie life |

---

## 4. Database registry (SQL Server, database `spotr`)

### 4.1 Migrations
| Version | File | Does | Status |
|---|---|---|---|
| V1 | `V1__baseline.sql` | baseline, no objects | live |
| V2 | `V2__staff_gyms_tokens.sql` | `gyms`, `staff`, `staff_refresh_tokens` + indexes | live |
| V3 | `V3__plans_members_memberships.sql` | `plans`, `members`, `memberships` + indexes | live |
| V4 | `V4__payments.sql` | memberships + `joining_fee_minor`, `discount_minor`; `payments` | live |
| V5 | `V5__member_auth.sql` | `member_otps`, `member_refresh_tokens` | live |
| V6 | `V6__check_ins.sql` | gyms + `checkin_code` (backfilled, unique); `check_ins` | live |
| V7 | `V7__trainers_pt.sql` | staff role/active/shifts; `trainer_invites`, `pt_packages`, `pt_sessions`; payments → membership **or** PT package | live |
| V8 | `V8__leads.sql` | `leads` + two indexes | live |
| V9 | `V9__request_ip.sql` | `request_ip` on `member_otps` and `leads` + indexes (per-IP limits) | live |
| V10 | `V10__colours.sql` | `light_main`, `light_accent`, `dark_main`, `dark_accent` + CHECKs on `gyms`, `staff`, `members` | live |

### 4.2 Tables
| Table | Purpose | Key columns | Created in | Status |
|---|---|---|---|---|
| `gyms` | one gym (setup, settings, public link) | `id`, `slug` (unique, locked), `upi_id` (nullable), `opening_hours` (JSON) | V2 | live |
| `staff` | owners (later trainers) | `id`, `gym_id` (null until setup), `email`, `phone`, `role` | V2 | live |
| `staff_refresh_tokens` | one row per signed-in device | `staff_id`, `token_hash` (SHA-256), `expires_at`, `revoked_at` | V2 | live |
| `plans` | membership products | `gym_id`, `name` (unique among active), `duration_count`/`duration_unit`, `price_minor`, `archived` | V3 | live |
| `members` | people who train at a gym | `gym_id`, `phone` (unique per gym incl. archived), `name`, optional details, `archived` | V3 | live |
| `memberships` | a member on a plan for dates | `gym_id`, `member_id`, `plan_id`, plan snapshot, `start_date`, `end_date` (inclusive), `created_by` | V3 | live |
| `payments` | money received for a membership; voided, never deleted | `gym_id`, `membership_id`, `member_id`, `amount_minor`, `method`, `paid_on`, `voided_at/by/reason` | V4 | live |
| `member_otps` | sign-in codes (HMAC only); **no gym_id** (PRD-004 Q10) | `phone`, `code_hash`, `expires_at`, `attempts`, `consumed_at`, `created_at`, `request_ip` (V9) | V5, V9 | live |
| `member_refresh_tokens` | one row per signed-in member device | `member_id`, `token_hash`, `expires_at`, `revoked_at` | V5 | live |
| `check_ins` | one member visit per day | `gym_id`, `member_id`, `checked_in_on`, `checked_in_at`, `source`, `recorded_by` | V6 | live |
| `trainer_invites` | single-use 7-day trainer invite links | `gym_id`, `name`, `phone`, `token_hash`, `expires_at`, `accepted_at` | V7 | live |
| `pt_packages` | PT sessions sold to a member with a trainer | `gym_id`, `member_id`, `trainer_id`, `sessions_total`, `price_minor`, `start_date` | V7 | live |
| `pt_sessions` | one PT session used | `gym_id`, `package_id`, `session_on`, `logged_by` | V7 | live |
| `leads` | free-trial requests from the public page | `gym_id`, `name`, `phone`, `preferred_date`, `note`, `status`, `created_at`, `request_ip` (V9) | V8, V9 | live |
| `flyway_schema_history` | Flyway's record of applied migrations (managed by Flyway, never edit) | `version`, `success` | Flyway | live |

### 4.3 Indexes and constraints
| Name | Table | Columns | Type | Created in |
|---|---|---|---|---|
| `ux_gyms_slug` | gyms | slug | unique | V2 |
| `ck_gyms_opening_hours_json` | gyms | opening_hours | check `ISJSON` | V2 |
| `ux_staff_email`, `ux_staff_phone` | staff | email / phone | unique | V2 |
| `ix_staff_gym_id` | staff | gym_id | index | V2 |
| `ux_staff_owner_gym` | staff | gym_id where role = OWNER and gym_id not null | filtered unique | V2 |
| `ck_staff_role` | staff | role in (OWNER) | check | V2 |
| `ux_staff_refresh_tokens_token_hash` | staff_refresh_tokens | token_hash | unique | V2 |
| `ix_staff_refresh_tokens_staff_id` | staff_refresh_tokens | staff_id | index (FK, cascade delete) | V2 |
| `ix_plans_gym` | plans | gym_id | index | V3 |
| `ux_plans_gym_name` | plans | (gym_id, name) where archived = 0 | filtered unique | V3 |
| `ck_plans_duration`, `ck_plans_price` | plans | 1–365 days / 1–24 months; 0–100,000,000 paise | check | V3 |
| `ux_members_gym_phone` | members | (gym_id, phone) | unique | V3 |
| `ix_members_gym_name` | members | (gym_id, archived, name) | index | V3 |
| `ck_members_gender` | members | gender in (MALE, FEMALE, OTHER, UNSPECIFIED) | check | V3 |
| `ix_memberships_gym_member_end` | memberships | (gym_id, member_id, end_date DESC) | index (latest membership) | V3 |
| `ck_memberships_dates` | memberships | end_date ≥ start_date | check | V3 |
| `ck_memberships_money` | memberships | fee ≥ 0, discount ≥ 0, discount ≤ price + fee | check | V4 |
| `ix_payments_gym_membership` | payments | (gym_id, membership_id) | index | V4 |
| `ix_payments_gym_paid_on` | payments | (gym_id, paid_on) | index (monthly report) | V4 |
| `ck_payments_amount`, `ck_payments_method`, `ck_payments_void` | payments | amount > 0; UPI/CASH; void fields all-or-none | check | V4 |
| `ix_member_otps_phone_created` | member_otps | (phone, created_at DESC) | index (latest code, hourly count) | V5 |
| `ix_member_otps_ip_created`, `ix_leads_ip_created` | member_otps, leads | (request_ip, created_at) | index (per-IP limits) | V9 |
| `ck_{gyms,staff,members}_{light,dark}_{main,accent}` | gyms, staff, members | `#` + 6 hex digits | check | V10 |
| `ux_member_refresh_tokens_token_hash`, `ix_member_refresh_tokens_member_id` | member_refresh_tokens | token_hash; member_id | unique; index (FK, cascade) | V5 |
| `ux_gyms_checkin_code` | gyms | checkin_code | unique | V6 |
| `ux_check_ins_member_day` | check_ins | (member_id, checked_in_on) | unique (one per day) | V6 |
| `ix_check_ins_gym_day` | check_ins | (gym_id, checked_in_on) | index | V6 |
| `ck_check_ins_source` | check_ins | source in (MEMBER, STAFF) | check | V6 |
| `ck_staff_role` (re-created), `ck_staff_shifts_json` | staff | role in (OWNER, TRAINER); shifts is JSON | check | V7 |
| `ux_trainer_invites_token_hash`, `ix_trainer_invites_gym` | trainer_invites | token_hash; gym_id | unique; index | V7 |
| `ix_pt_packages_gym_member`, `ix_pt_packages_gym_trainer` | pt_packages | (gym_id, member_id); (gym_id, trainer_id) | index | V7 |
| `ix_pt_sessions_gym_package` | pt_sessions | (gym_id, package_id) | index | V7 |
| `ck_leads_status`, `ix_leads_gym_created`, `ix_leads_gym_phone_created` | leads | status values; (gym_id, created_at DESC); (gym_id, phone, created_at) | check; index; index | V8 |
| `ck_payments_target`, `ix_payments_gym_pt_package` | payments | exactly one of membership_id / pt_package_id; (gym_id, pt_package_id) | check; index | V7 |

### 4.4 Stored procedures, functions, views, triggers
| Name | Kind | Does | Created in | Status |
|---|---|---|---|---|
| — | | | | none |

spotr uses JPA repositories for data access. A stored procedure, view or trigger is added only when a PRD needs it (e.g. a heavy report) and the user agrees; it's then listed here.

---

## 5. External services
| Service | Used for | Status |
|---|---|---|
| UPI deep links (`upi://pay`) | fee payment links + QR | live (PRD-003, web `lib/upi.ts`) |
| WhatsApp click-to-chat (`wa.me`) | reminders | live (PRD-003, web `lib/whatsapp.ts`) |
| SMS / OTP provider | member login codes | dev sender only (`DevSmsSender` logs); real provider + DLT to be decided |

---

## 6. How to update this file
- **Adding** something: add a row with status `planned` when its PRD's build plan is approved, then flip it to `live` when it's built and verified.
- **Changing** a signature, path or column: edit the row in the same change.
- **Removing**: mark the row `deprecated` with what replaces it, then delete the row once nothing uses it.
- Keep rows short: name, where it lives, what it does in one line.
