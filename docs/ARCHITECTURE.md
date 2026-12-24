# spotr architecture rules

The rules every backend and frontend change follows. Read this file before you write any code (step 2 of the gate in [CLAUDE.md](../CLAUDE.md)).
The coding behaviour comes from the **ponytail** and **karpathy-guidelines** skills; the React rules from **vercel-react-best-practices**.

---

## 1. How to write code (all of the codebase)

### Think before coding
- State your assumptions. If a PRD or its grill answers leave something open, **stop and ask**. Never pick one reading silently.
- When a simpler approach exists than the one the PRD implies, say so before building.

### Smallest complete change
Take the first option that fully works:
1. Does it need to exist? Skip anything the PRD does not ask for, and name what you skipped in one line.
2. Is it already in this codebase? Check [SYSTEM_DESIGN.md](SYSTEM_DESIGN.md) first, then search the code. Reuse or extend it the way the code around it does. **Never create a second component, hook, helper, endpoint, service, table or stored procedure that does the same job.**
3. Standard library or framework feature (Spring, React, Tailwind)? Use it.
4. An installed dependency? Use it. **Never add a dependency for a few lines.** A new dependency needs the user's OK.
5. Otherwise, the minimum code that works.

- No abstraction, interface, wrapper, config option or "for later" code nobody asked for. Deletion beats addition.
- Finish every part the change reaches: callers, tests, migrations, types and the API client. A half-wired feature is not "small".
- Comment only the *why* the code cannot show, in one line.
- A known-limited shortcut gets: `// shortcut: <the limit>, <when to upgrade>`.

### Surgical changes
- Touch only what the PRD needs. Don't reformat, rename or "improve" code next to it.
- Remove only what *your* change made unused; mention other dead code, don't delete it.
- Every changed line traces back to the PRD.

### Never cut
Validation at trust boundaries (every request body), tenancy and authorization checks, error handling that prevents data loss, money and date correctness (§5), and accessibility (see THEME.md).

### Done means verified
Each PRD becomes checks: `1. step → verify: check`. New non-trivial logic (a branch, a loop, money, dates or security) gets at least one test. Trivial changes need none.

---

## 2. Repository layout

```
spotr/
├── spotr-api/     Spring Boot 4 · Java 21 · SQL Server 2022 · Flyway
├── spotr-web/     React 19 · TypeScript · Vite · Tailwind 4 · TanStack Query
└── docs/          ARCHITECTURE.md · THEME.md · TASKS.md · prd/
```

---

## 3. Domain model (the words everyone uses)

| Term | Meaning |
|---|---|
| **Gym** | One independent gym. The tenant: everything below belongs to exactly one gym. |
| **Staff** | A person who logs into the owner dashboard: role `OWNER` or `TRAINER` (later `FRONT_DESK`). Email + password. |
| **Member** | A person who trains at the gym. Identified by phone number. Logs in with phone + OTP to see their member page. |
| **Plan** | A membership product: name, duration (days or months), price. E.g. "Monthly ₹1,200". |
| **Membership** | A member on a plan for a date range (`start_date`, `end_date`). Renewals create a new membership row; history is kept. |
| **Payment** | Money received for a membership (or PT package): amount, method (`UPI`, `CASH`), date, recorded by which staff. |
| **Check-in** | A member's visit on a day. |
| **Lead** | A prospect from the public page (free-trial request). |

A person who is a member at two gyms is two separate members (one per gym). Cross-gym identity is out of scope until a PRD says otherwise.

---

## 4. Backend rules (`spotr-api`)

### Package layout: by feature, not by layer
```
com.spotr
├── config/        security, CORS, app-wide beans
├── common/        ApiError handling, Money and date helpers (only when 2+ features need them)
├── auth/          staff and member authentication, tokens
├── gym/           gym profile and settings
├── plan/
├── member/
├── membership/
├── payment/
├── attendance/
├── staff/
└── lead/
```
Each feature has `XController → XService → XRepository` plus its entities and `dto/`. **No separate interface for a service** with one implementation.

### Layers
- **Controller:** HTTP only. Maps DTO ↔ service call, `@Valid` on every request body, no business logic, no repository calls.
- **Service:** business rules and `@Transactional` boundaries. The only place that writes to repositories.
- **Repository:** Spring Data JPA interfaces. Custom queries with `@Query` only when derived names get unreadable.
- **Entity:** JPA classes, never returned from controllers. DTOs are Java `record`s.

### Multi-tenancy (non-negotiable)
- Every gym-owned table has `gym_id UNIQUEIDENTIFIER NOT NULL REFERENCES gyms(id)`, and an index that starts with `gym_id`.
- The caller's gym comes **from the authenticated token**, never from the request body or a query parameter.
- Every repository method used by a request filters by `gym_id`. Loading by `id` alone is a bug; use `findByIdAndGymId`.
- A record from another gym returns **404**, never 403, so ids from other gyms reveal nothing.
- Every PRD that adds an endpoint includes a test proving gym A can't read or change gym B's data.

### Two kinds of user
- **Staff** (owner, trainer): email + password, BCrypt hashes, access token (JWT) + refresh token in an `HttpOnly`, `SameSite=Strict` cookie. Roles are checked in the service layer.
- **Members**: phone + OTP, their own token with a `member` scope. Member tokens can never reach `/api/app/**` (staff routes), and staff tokens can't reach `/api/me/**` (member routes).
- Route groups: `/api/auth/**` (sign in/up), `/api/app/**` (staff, gym-scoped), `/api/me/**` (member), `/api/public/**` (public gym page, trials).

### Database: SQL Server 2022
The machine can't run Docker (firmware blocks virtualization), so local development uses the **SQL Server 2022 Developer** instance already installed as a Windows service (`MSSQLSERVER`, TCP 1433). spotr has its own database `spotr` and SQL login `spotr` (db_owner of `spotr` only). The password lives in `spotr-api/.env.local` (git-ignored, read through `spring.config.import`). **Never touch the other databases on this instance.**

- **Flyway owns the schema.** `ddl-auto: validate`. New table or column = new `V{n}__description.sql`. **Never edit a migration that has already run.**
- Write T-SQL for SQL Server. Column types:

| Need | Type |
|---|---|
| Primary key / foreign key | `id UNIQUEIDENTIFIER NOT NULL DEFAULT NEWSEQUENTIALID() PRIMARY KEY` (Java `UUID`) |
| Text | `NVARCHAR(n)` (Unicode, so Hindi and other scripts work), never `VARCHAR` for user text |
| Money (paise) | `BIGINT` |
| Date only (membership dates) | `DATE` |
| Timestamp | `DATETIMEOFFSET(3)` holding UTC (Java `Instant`), e.g. `created_at DATETIMEOFFSET(3) NOT NULL DEFAULT SYSUTCDATETIME()` |
| Yes/no | `BIT` |
| JSON (e.g. opening hours) | `NVARCHAR(MAX)` with `CHECK (ISJSON(col) = 1)` |
| Enum-like values | `NVARCHAR(20)` with a `CHECK (col IN (...))` |
| Optimistic lock | `version INT NOT NULL DEFAULT 0` with JPA `@Version` |

- **Unique when present** (e.g. phone): a filtered unique index, `CREATE UNIQUE INDEX ... WHERE phone IS NOT NULL`.
- **Case-insensitive email:** the database collation (`SQL_Latin1_General_CP1_CI_AS`) already compares case-insensitively; still store emails lowercase.
- Table names: plural snake_case (`memberships`). Columns snake_case.
- Timestamps: `created_at` on every table, plus `updated_at` where rows change.
- Foreign keys and the indexes they need are declared in the migration. SQL Server allows only one cascade path per table: use `ON DELETE CASCADE` sparingly and say why.
- Optimistic locking (`@Version`) on rows several staff can edit at once (members, memberships).
- Delete sparingly: members are archived (`archived_at`), never hard-deleted, because payments point at them.

### API conventions
- REST, plural nouns: `GET /api/app/members?status=expiring`, `POST /api/app/members/{id}/payments`.
- Status codes: `200` read/update, `201` create (with body), `204` delete, `400` validation, `401` no or bad token, `403` wrong role, `404` not found or not in your gym, `409` version conflict or duplicate.
- One error shape everywhere (Spring's `ProblemDetail`): `{ "type", "title", "status", "detail", "errors": { field: message } }`.
- Lists that can grow are paginated: `?page=0&size=20`, response `{ items, page, size, total }`.
- `POST` that records a payment accepts an `Idempotency-Key` header, so a double-tap never records two payments.
- JSON field names camelCase. Dates `YYYY-MM-DD`, timestamps ISO-8601 UTC. Money as in §5.

### Security
- Passwords hashed with BCrypt via Spring Security's `PasswordEncoder`. OTPs are random 6 digits, stored hashed, expire in 5 minutes, max 5 attempts.
- Never log tokens, passwords, OTPs or full request bodies. Phone numbers in logs are masked (`+91******3210`).
- Config and secrets come from environment variables with local defaults in `application.yml`. Never commit real secrets.

### Backend tests
- Service logic (especially money, dates, tenancy): plain JUnit tests, no Spring context.
- Controllers: `@WebMvcTest` slice tests.
- Database-backed tests run against the local SQL Server `spotr` database (no Docker or Testcontainers on this machine). Tests that write data clean up after themselves (`@Transactional` rollback or explicit deletes).
- Production database hosting (Azure SQL or similar) is decided before launch; keep SQL standard where it costs nothing, so the database layer stays the only part that would change.

---

## 5. Money and date rules (non-negotiable)

**Money**
- **Store and compute money as `long` paise.** Never `double` or `float`. JSON sends `amountMinor: 120000` (₹1,200). Currency is always INR for now.
- A payment can be partial. A membership's balance = plan price − discounts − sum of its payments. Never store a balance that can be computed.
- Payment methods: `UPI`, `CASH` (more only through a PRD). A UPI payment is confirmed by staff ("mark paid"); spotr never claims a UPI payment succeeded on its own.
- UPI pay links use the standard deep-link format `upi://pay?pa=<gym UPI ID>&pn=<gym name>&am=<rupees>&cu=INR&tn=<note>`. The amount in the link is derived from paise, formatted with two decimals.

**Dates**
- Membership dates (`start_date`, `end_date`, due dates) are `date` (`LocalDate`), interpreted in the gym's timezone (Asia/Kolkata for now). Never derive them from a UTC timestamp's date.
- `end_date` is **inclusive**: a 1-month plan starting 2027-01-15 ends 2027-02-14.
- Month-based plans add calendar months (`plusMonths`), then subtract one day. Jan 31 + 1 month ends Feb 27/28 as `LocalDate` decides; tests cover month-end starts.
- Member status is computed from dates, not stored: `ACTIVE` (today ≤ end_date − 7), `EXPIRING` (within 7 days of end_date), `EXPIRED` (today > end_date). The 7-day window is a gym setting later.
- Every date function has unit tests covering month ends, leap years and the expiry boundary day.

---

## 6. Notifications and external services

- Reminders start as **WhatsApp click-to-chat links** (`https://wa.me/<phone>?text=<message>`) that staff tap to send. No WhatsApp Business API or paid SMS until a PRD decides it.
- OTP SMS needs a provider (and DLT registration in India). It's chosen in the member-login PRD; until then, code talks to a `SmsSender` with a dev implementation that logs a masked message. This is the one interface allowed ahead of time, because the real provider is a decided future need.

---

## 7. Frontend rules (`spotr-web`)

### Layout
```
src/
├── main.tsx, App.tsx      providers + routes only
├── lib/                   api.ts (fetch helper), money.ts, dates.ts, queryClient
├── features/<feature>/    api.ts (query + mutation hooks), components, pages
├── components/            shared UI used by 2+ features
└── index.css              Tailwind + theme tokens (see THEME.md)
```
- **Owner dashboard** lives under `/app/...`: works on a front-desk laptop (sidebar at ≥1024px) and on the owner's phone (bottom nav).
- **Member pages** under `/me/...`: phone-first, minimal.
- **Public gym page** under `/g/<gym-slug>`.

### Data and state
- **Server state lives in TanStack Query.** Never copy query data into `useState`. Query keys are arrays starting with the feature: `['members', { status }]`.
- All HTTP goes through `lib/api.ts`. No bare `fetch` in components.
- After a mutation, invalidate the affected keys. Use optimistic updates only where the PRD asks.
- Local UI state uses `useState`. No global store (Redux, Zustand) unless a PRD needs it and the user agrees.
- Forms: controlled inputs with validation that matches the backend's. Add a form library only when a form gets complex, after asking.

### React rules (from vercel-react-best-practices)
- **No waterfalls:** start independent queries in parallel (sibling `useQuery`s or `useQueries`), never one after another.
- **Bundle:** import directly from the module, no barrel `index.ts` files. Lazy-load the three areas (`/app`, `/me`, `/g`) with `React.lazy`, so members never download the owner dashboard.
- **Re-renders:** derive values during render, not in `useEffect`. No effect for things an event handler can do. Never define a component inside another component. Functional `setState` when the next state depends on the previous one.
- **Rendering:** use a ternary for conditional JSX, not `&&` with numbers (a `0` count must not render as `0`). Virtualize lists longer than about 100 rows (member lists).
- Keep `useMemo`/`useCallback` for measured costs, not by default.

### TypeScript
- `strict` stays on. No `any`; use `unknown` and narrow. API response types live next to their hooks in `features/<x>/api.ts`.
- Money in the UI is `amountMinor: number` and is formatted only through `lib/money.ts`. Dates stay `YYYY-MM-DD` strings until displayed through `lib/dates.ts`.

### Frontend checks
`npm run build` (typecheck + bundle) and `npm run lint` must pass. UI changes are also checked in the browser preview against THEME.md at 375px and 1280px.
