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
| `*` | redirect to `/` | `App.tsx` | — | live | PRD-001 |
| ~~`/`~~ | ~~`Home` (ping page)~~ | ~~`pages/Home.tsx`~~ | | removed (D7) | foundation |

### 2.2 Shared components (`components/`, used by 2+ features)
| Component | Props | File | Status | Notes |
|---|---|---|---|---|
| `Wordmark` | `size?: 'lg' \| 'sm'` | `components/Wordmark.tsx` | live | `spotr.` with lime dot |
| `Button` | button props + `variant?: 'primary' \| 'secondary' \| 'ghost'`, `loading?` | `components/Button.tsx` | live | 44px; spinner + disabled while loading; type defaults to `button` |
| `TextField` | input props + `label`, `error?`, `helper?`, `prefix?`, `suffix?` | `components/TextField.tsx` | live | label above, error/helper below, `aria-describedby`; 16px text |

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

### 2.5 Helpers (`lib/` and feature helpers)
| Function | Signature | Does | File | Status |
|---|---|---|---|---|
| `api` | `api<T>(path, init?) => Promise<T>` | fetch `/api{path}` with JSON + Bearer token; on 401 refreshes once and retries; throws `ApiError` | `lib/api.ts` | live |
| `ApiError` | `{ status, message, errors: Record<field, msg> }` | error from a `ProblemDetail` | `lib/api.ts` | live |
| `refreshSession` | `() => Promise<Session \| null>` | swap refresh cookie for a new access token; concurrent calls share one request | `lib/api.ts` | live |
| `setAccessToken`, `setOnSessionLost` | | in-memory token; callback when a refresh fails | `lib/api.ts` | live |
| `isIndianMobile`, `isEmail` | `(raw: string) => boolean` | same rules as the API | `lib/validation.ts` | live |
| `useDebouncedValue` | `(value, ms) => value` | value after it stops changing | `lib/useDebouncedValue.ts` | live |
| `hoursProblem`, `DEFAULT_HOURS`, `DAY_NAMES` | | opening-hours rules (mirror `OpeningHours.problem()`), default week | `features/gym/openingHours.ts` | live |
| `lib/money.ts`, `lib/dates.ts` | | | | planned with PRD-002/003 |

### 2.6 Icons
`lucide-react` (only icon library). Used so far: `House`, `Users`, `IndianRupee`, `ScanLine`, `Ellipsis`, `Eye`, `EyeOff`, `Check`, `Circle`, `LoaderCircle`, `Copy`, `Plus`, `X`, `Settings`, `LogOut`, `ChevronRight`, `Info`.

### 2.7 Design tokens (`index.css`, mirrors THEME.md)
| Group | Tokens | Status |
|---|---|---|
| Colours | `ink`, `surface`, `surface-2`, `line`, `text`, `text-muted`, `text-faint`, `fr`, `on-fr`, `ok`, `warn`, `danger`, `info` | live |
| Fonts | `font-display` (Outfit), `font-sans` (Work Sans) | live |
| Radius | `rounded-sm` 8, `rounded-md` 12, `rounded-lg` 16, `rounded-xl` 24 | live |
| Shadows | `shadow-border`, `shadow-border-hover` | live |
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

### 3.2 Services
| Service | Public methods | Status | Notes |
|---|---|---|---|
| `auth.StaffAuthService` | `signup`, `signin`, `refresh`, `logout` | live | same 401 for wrong email/password |
| `auth.JwtService` | `issue(Staff)`; static `staffId(jwt)`, `gymId(jwt)`, `role(jwt)` | live | **use these to read the caller from a token** |
| `auth.RefreshTokenService` | `issue(staffId)`, `consume(raw)`, `revoke(raw)`, `ttl()` | live | SHA-256 hashes only; rotation |
| `gym.GymService` | `create(staffId, req)`, `update(gymId, req)`, `find(gymId)`, `slugAvailable(slug)` | live | gym id always from the token |

### 3.3 Repositories
| Repository | Entity | Custom methods | Status |
|---|---|---|---|
| `staff.StaffRepository` | `Staff` | `findByEmail`, `existsByEmail`, `existsByPhone` | live |
| `auth.RefreshTokenRepository` | `RefreshToken` | `findByTokenHash`, `revokeIfActive(hash, now)` (atomic) | live |
| `gym.GymRepository` | `Gym` | `existsBySlug` | live |

### 3.4 Entities (JPA)
| Entity | Table | Status |
|---|---|---|
| `staff.Staff` (+ enum `Staff.Role`: `OWNER`) | `staff` | live |
| `auth.RefreshToken` | `staff_refresh_tokens` | live |
| `gym.Gym` (slug has no setter) | `gyms` | live |
| `gym.OpeningHours` (record, stored as JSON in `gyms.opening_hours`; `problem()`, `tidy()`) | — | live |

### 3.5 DTOs (records)
| DTO | Used by | Status |
|---|---|---|
| `staff.StaffDto` | auth responses, `/me` | live |
| `staff.MeController.MeResponse` | `GET /api/app/me` | live |
| `auth.AuthDtos.SignupRequest`, `SigninRequest`, `AuthResponse` | auth endpoints | live |
| `gym.GymDtos.GymRequest`, `GymDto`, `SlugAvailability` | gym endpoints, `/me` | live |

### 3.6 Configuration and beans
| Class / bean | Does | Status |
|---|---|---|
| `config.SecurityConfig.securityFilterChain` | stateless; CSRF off; open `/api/ping`, `/actuator/health`, `/api/auth/**`; `/api/app/**` needs `SCOPE_staff`; JWT resource server | live |
| `config.SecurityConfig.passwordEncoder` | BCrypt | live |
| `config.SecurityConfig.jwtKey`, `jwtEncoder`, `jwtDecoder` | HS256 with `JWT_SECRET` (≥ 32 bytes) | live |
| `config.SecurityConfig.corsConfigurationSource` | CORS for `spotr.cors.allowed-origins` (default `http://localhost:5173`), credentials allowed | live |

### 3.7 Shared helpers (`common/`)
| Class.method | Does | Status |
|---|---|---|
| `common.ApiException` (`badRequest`, `unauthorized`, `notFound`, `conflict`) | expected error with status + field | live |
| `common.ApiExceptionHandler` | all errors → `ProblemDetail` with `errors: { field: message }` | live |
| `common.PhoneNumbers.normalize`, `isValid` | Indian mobile → `+91XXXXXXXXXX` | live |
| `@common.IndianMobile` | request-field check using `PhoneNumbers` | live |

### 3.8 Configuration properties
| Property | Env var | Default | Used for |
|---|---|---|---|
| `spring.datasource.url` | `DB_URL` | `jdbc:sqlserver://localhost:1433;databaseName=spotr;encrypt=true;trustServerCertificate=true` | database |
| `spring.datasource.username` | `DB_USER` | `spotr` | database |
| `spring.datasource.password` | `DB_PASSWORD` | (from `.env.local`) | database |
| `spotr.cors.allowed-origins` | `CORS_ORIGINS` | `http://localhost:5173` | CORS |
| `server.port` | `PORT` | `8080` | API port |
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

### 4.2 Tables
| Table | Purpose | Key columns | Created in | Status |
|---|---|---|---|---|
| `gyms` | one gym (setup, settings, public link) | `id`, `slug` (unique, locked), `upi_id` (nullable), `opening_hours` (JSON) | V2 | live |
| `staff` | owners (later trainers) | `id`, `gym_id` (null until setup), `email`, `phone`, `role` | V2 | live |
| `staff_refresh_tokens` | one row per signed-in device | `staff_id`, `token_hash` (SHA-256), `expires_at`, `revoked_at` | V2 | live |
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

### 4.4 Stored procedures, functions, views, triggers
| Name | Kind | Does | Created in | Status |
|---|---|---|---|---|
| — | | | | none |

spotr uses JPA repositories for data access. A stored procedure, view or trigger is added only when a PRD needs it (e.g. a heavy report) and the user agrees; it's then listed here.

---

## 5. External services
| Service | Used for | Status |
|---|---|---|
| UPI deep links (`upi://pay`) | fee payment links | planned (PRD-003) |
| WhatsApp click-to-chat (`wa.me`) | reminders | planned (PRD-003) |
| SMS / OTP provider | member login | to be decided (PRD-004) |

---

## 6. How to update this file
- **Adding** something: add a row with status `planned` when its PRD's build plan is approved, then flip it to `live` when it's built and verified.
- **Changing** a signature, path or column: edit the row in the same change.
- **Removing**: mark the row `deprecated` with what replaces it, then delete the row once nothing uses it.
- Keep rows short: name, where it lives, what it does in one line.
