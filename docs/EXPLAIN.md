# How spotr is built, explained simply

This file explains, in plain language, **every step taken while building spotr**: what each part of the code does and **why** it's written that way. It's written for someone new to programming.

It is updated **at the same time as the code** (rule in [CLAUDE.md](../CLAUDE.md)). Newest steps go at the bottom of the "Build log".

---

## The big picture

spotr is a website for gyms. Like most websites, it has three parts that talk to each other:

```
 ┌──────────────┐        ┌──────────────┐        ┌──────────────┐
 │  spotr-web   │  HTTP  │  spotr-api   │  SQL   │  SQL Server  │
 │  (frontend)  │ ─────▶ │  (backend)   │ ─────▶ │  (database)  │
 │ what you see │ ◀───── │  the brain   │ ◀───── │  the memory  │
 └──────────────┘  JSON  └──────────────┘        └──────────────┘
```

- **Frontend (`spotr-web`)**: the screens in the browser. Built with **React**, a library for building screens out of small reusable pieces called *components*.
- **Backend (`spotr-api`)**: a program on a server that receives requests ("give me this gym's members"), checks the person is allowed, applies the business rules, and talks to the database. Built with **Spring Boot**, a popular Java framework.
- **Database (SQL Server)**: where data is stored permanently, in tables (like spreadsheets with strict columns).

They talk using **HTTP** (the same thing your browser uses for any website) and **JSON** (a simple text format for data, like `{"name": "iron house"}`).

---

## Words you'll see

| Word | Meaning |
|---|---|
| **API** | The list of "doors" the backend offers, e.g. `GET /api/ping`. The frontend knocks on these doors. |
| **Endpoint** | One of those doors: a method (`GET`, `POST`…) plus a path (`/api/ping`). |
| **Component** | A reusable piece of screen in React, written as a function that returns what to show. |
| **Migration** | A numbered SQL file that changes the database structure (adds a table, a column…). They run in order, once each. |
| **Dependency** | Code written by someone else that we download and use (e.g. React, Spring). |
| **Environment variable** | A setting given to a program from outside its code, e.g. a password. Keeps secrets out of the code. |
| **Token** | A signed "pass" the backend gives you after login, so you don't send your password on every request. |
| **PRD** | Product Requirements Document: a written description of one feature, agreed before building it. |

---

## How the project is organised

```
spotr/
├── CLAUDE.md          rules the AI assistant must follow
├── README.md          how to run the project
├── docs/              all planning documents (PRDs, rules, theme, this file)
├── spotr-api/         the backend (Java + Spring Boot)
└── spotr-web/         the frontend (React + TypeScript)
```

**Why two separate folders?** Frontend and backend are different programs, in different languages, and run separately. Keeping them apart keeps each one simple.

---

## The backend, file by file (`spotr-api`)

### `pom.xml`: the shopping list
Lists every library the backend needs and their versions. **Maven** (Java's build tool) reads it, downloads the libraries and builds the program.
- `spring-boot-starter-webmvc`: lets the backend answer HTTP requests.
- `spring-boot-starter-security`: login and access control. Without it, anyone could call any endpoint.
- `spring-boot-starter-data-jpa`: lets Java objects be saved to and loaded from database tables without writing every SQL query by hand.
- `mssql-jdbc`: the "driver" that lets Java talk to SQL Server.
- `spring-boot-starter-flyway` + `flyway-sqlserver`: runs our database migrations automatically at startup.
- `spring-boot-starter-security-oauth2-resource-server`: Spring's ready-made code for making and checking sign-in tokens (JWTs). Added in PRD-001.
- `spring-boot-starter-validation`: checks incoming data (e.g. "email must look like an email").
- `spring-boot-starter-actuator`: adds a health-check endpoint so we can see if the server is alive.

### `mvnw`, `mvnw.cmd`, `.mvn/`: Maven without installing Maven
The "Maven wrapper". Running `./mvnw` downloads the right Maven version the first time. **Why:** anyone can build the project without installing extra tools.

### `SpotrApiApplication.java`: the on switch
```java
@SpringBootApplication
public class SpotrApiApplication {
    public static void main(String[] args) {
        SpringApplication.run(SpotrApiApplication.class, args);
    }
}
```
- `main` is where every Java program starts.
- `@SpringBootApplication` tells Spring: "scan this package, find all my classes, and wire them together". That's why we never have to create controllers by hand: Spring finds them.

### `config/SecurityConfig.java`: the security guard
Decides **who can call which endpoint**.
- `csrf.disable()`: CSRF is an attack that tricks a logged-in browser into sending a request. It mainly matters for cookie-based logins on every request. We use tokens instead, and the one cookie we'll use (for refreshing logins) is `SameSite=Strict`, which blocks that attack. So the extra CSRF check isn't needed.
- `cors(...)`: browsers block a page from calling a different address unless the server allows it. This allows our frontend (`http://localhost:5173`) to call the backend.
- `SessionCreationPolicy.STATELESS`: the server doesn't remember you between requests; you prove who you are with a token every time. **Why:** simpler and scales to many servers.
- `.requestMatchers("/actuator/health", "/api/ping").permitAll()`: these two are open to everyone (to check the server is alive).
- `.anyRequest().authenticated()`: **everything else is locked** until login exists. Safe by default: we open doors on purpose, never by accident.

### `web/PingController.java`: the "are you alive?" door
```java
@GetMapping("/api/ping")
Map<String, Object> ping() {
    return Map.of("app", "spotr", "status", "ok", "time", Instant.now().toString());
}
```
- `@RestController` says "this class answers HTTP requests and returns data (JSON)".
- `@GetMapping("/api/ping")` connects the URL to this function.
- It returns a small map, which Spring turns into JSON: `{"app":"spotr","status":"ok","time":"..."}`.
- **Why it exists:** the frontend calls it to show "api connected". It proves all three parts are wired together.

### `application.yml`: the settings file
- `datasource.url`: where the database is (`localhost:1433`, database `spotr`). Written as `${DB_URL:default}`, which means "use the environment variable `DB_URL` if it exists, otherwise this default". **Why:** the same code runs on your laptop and on a real server with different settings.
- `password: ${DB_PASSWORD:}`: the password is **never** written in the code. It's read from `.env.local`.
- `config.import: optional:file:.env.local[.properties]`: loads that private file if it exists. `optional` means production servers (which won't have the file) still start.
- `ddl-auto: validate`: Hibernate (the database helper) only **checks** that tables match our Java classes; it never changes the database on its own. Only Flyway migrations may change it. **Why:** changes to the database are written down, numbered and repeatable, never accidental.
- `hibernate.jdbc.time_zone: UTC`: all timestamps are saved in UTC (world time). India's time is added only when showing them. **Why:** avoids confusing time bugs.

### `.env.local`: the private password file
Holds `DB_USER` and `DB_PASSWORD`. Listed in `.gitignore`, so it's **never** uploaded with the code. Each developer has their own.

### `db/migration/V1__baseline.sql`: the first database change
Just `SELECT 1;`, a placeholder. It gives Flyway a starting point. Real tables arrive in `V2`, `V3`… **Why numbers:** Flyway runs them in order, exactly once, and records which ones ran in a table called `flyway_schema_history`.

### `db/migration/V2__staff_gyms_tokens.sql`: tables for owners, gyms and logins (PRD-001)
Creates three tables:
- `gyms`: one row per gym (name, link name `slug`, address, optional UPI ID, contact phone, opening hours).
  - `opening_hours` is stored as JSON text, with a `CHECK (ISJSON(...))` so the database refuses anything that isn't valid JSON. **Why JSON:** a week of time ranges is one small, self-contained thing that's always read and saved together; seven extra tables would add work and nothing else.
  - `version` lets two people editing the gym at once be detected instead of one silently overwriting the other.
- `staff`: people who sign in with email + password. `gym_id` is empty until the owner finishes setup.
- `staff_refresh_tokens`: one row per signed-in device. Only a **hash** of the token is stored (see below).

**Unique indexes** make the database itself refuse duplicates (same email, same phone, same gym link), even if two sign-ups arrive at the same instant. `ux_staff_owner_gym` is a *filtered* index: "among owners who have a gym, each gym appears once", so a gym can never get two owners by accident.

All times are `DATETIMEOFFSET` in UTC; IDs are `UNIQUEIDENTIFIER` (random-looking IDs, so nobody can guess "the next gym" by adding 1).

### `common/`: small shared pieces every feature uses
- **`ApiException`**: an error we *expect*, e.g. "this link is taken". It carries the HTTP status (400, 401, 404, 409), the message, and which form field it belongs to.
- **`ApiExceptionHandler`**: catches errors anywhere in the app and turns them into **one JSON shape** (`ProblemDetail`):
  ```json
  { "status": 409, "detail": "an account with this email already exists",
    "errors": { "email": "an account with this email already exists" } }
  ```
  **Why one shape:** the web app can always put `errors.<field>` under that field and `detail` above the button, without special cases per screen. It also handles: invalid form fields (400, all errors at once), unreadable JSON (400), and a duplicate that slipped past our checks and hit a unique index (409).
- **`PhoneNumbers`**: understands Indian mobile numbers. `normalize("98765 43210")` gives `+919876543210`. It accepts spaces, dashes and an optional `+91`, and insists on 10 digits starting 6–9. **Why store `+91…`:** one spelling per number, so "the same number" check is a simple equality.
- **`@IndianMobile`**: a label you put on a request field (`@IndianMobile String phone`) so Spring checks it automatically, using `PhoneNumbers`.

### `staff/`: who works at the gym
- **`Staff`**: the Java class that matches the `staff` table (an *entity*). `@Entity` tells JPA "save these objects in a table". `@CreationTimestamp` / `@UpdateTimestamp` fill the times automatically. The constructor is the only way to make one, so a staff member can't exist half-filled. `joinGym(...)` is called once, at gym setup.
- **`StaffRepository`**: database access for staff. We only write method *names* (`findByEmail`, `existsByPhone`); Spring Data writes the SQL from the name.
- **`StaffDto`**: what the web app is allowed to see about a staff member. **Why a separate class:** the entity has the password hash; the DTO doesn't, so it can never be sent by mistake.

### `auth/`: signing in and staying signed in
How it works, in one picture:
```
sign in ──▶ access token (JWT, 15 min)  → kept in the page's memory, sent as "Authorization: Bearer …"
        └─▶ refresh token (random, 30 days) → kept in an HttpOnly cookie the page can't read
access token expired? → POST /refresh with the cookie → new access token + NEW refresh token (old one dies)
```
**Why two tokens:** the access token is checked on every request without touching the database (fast), but it's short-lived so a stolen one is soon useless. The refresh token lives longer but sits in a cookie that page scripts can't read, and it's swapped for a new one every time it's used.

- **`JwtService`**: makes access tokens. A JWT is a small signed note: "staff 7f3…, role OWNER, gym a91…, valid until 10:15". It's signed with our secret (`JWT_SECRET` from `.env.local`), so nobody can change it without the signature breaking. `staffId(jwt)` / `gymId(jwt)` read those facts back out in controllers.
- **`RefreshToken`** + **`RefreshTokenRepository`**: the table row for one signed-in device, and its database access. `revokeIfActive` does "check it's still valid **and** mark it used" in **one** SQL statement. **Why:** if two requests use the same token at once, only one can win.
- **`RefreshTokenService`**:
  - `issue` makes 32 random bytes (from `SecureRandom`, the unguessable kind) and saves only the **SHA-256 hash**. **Why hash:** if someone ever copies the database, the hashes are useless to them, just like hashed passwords.
  - `consume` uses a token up (rotation): any unknown, expired, revoked or already-used token gets "please sign in again".
  - `revoke` is sign-out for this one device; other devices keep their own tokens.
- **`AuthDtos`**: the shapes of requests and responses. The `SignupRequest` record tidies input **before** it's checked: trims the name, lowercases the email. Its annotations (`@NotBlank`, `@Email`, `@Size(min = 8, max = 72)`) are the rules; Spring checks them because the controller says `@Valid`.
- **`StaffAuthService`**: the sign-up and sign-in rules.
  - Sign-up: password ≤ 72 *bytes* (BCrypt ignores anything after 72 bytes, and an emoji is 4 bytes), normalise the phone, refuse a duplicate email or phone with a message under the right field, hash the password with **BCrypt** (slow on purpose, so guessing passwords is expensive), save, and sign in straight away.
  - Sign-in: a wrong email and a wrong password give **exactly the same** answer, "email or password is wrong". **Why:** otherwise anyone could test which emails have accounts.
- **`StaffAuthController`**: the four doors `POST /api/auth/staff/signup | signin | refresh | logout`. It puts the refresh token in a cookie named `spotr_rt` that is:
  - `HttpOnly`: page JavaScript can't read it, so a malicious script can't steal it;
  - `SameSite=Strict`: the browser won't send it when another website makes the request;
  - `Secure`: only over HTTPS (browsers count `localhost` as secure);
  - `Path=/api/auth`: only sent to the auth doors, not to every request.

### `config/SecurityConfig.java` (updated for PRD-001)
- `/api/auth/**` is open (you can't be signed in before signing in). `/api/app/**` needs a valid access token with `scope=staff`.
- `.oauth2ResourceServer(jwt)` is Spring's built-in JWT checker: it reads `Authorization: Bearer …`, verifies the signature and expiry, and answers `401` if anything is wrong. **Why built-in:** checking tokens is security code; using Spring's tested version beats writing our own.
- Beans: `PasswordEncoder` (BCrypt), the signing key (refuses to start if `JWT_SECRET` is shorter than 32 bytes), and the matching encoder/decoder (HS256).

### `gym/`: setting up and editing the gym
- **`OpeningHours`**: the weekly timings, one entry per weekday (`mon`…`sun`), each "open or closed" plus up to two time ranges like `05:30–11:00`.
  - `problem()` checks what simple labels can't: an open day needs at least one range, at most two, closing after opening, no overlaps. It returns a friendly sentence ("the times on monday overlap") or nothing.
  - Times are text like `"05:30"`. **Why text:** `"05:30" < "11:00"` compares correctly as text, it's exactly what the browser's time picker gives, and there's no seconds or time-zone confusion.
  - `tidy()` empties the ranges of closed days so the saved JSON stays clean.
- **`Gym`**: the entity for the `gyms` table. There is deliberately **no way to change `slug`** after it's created (grill Q14), so even a bug elsewhere can't change it. `@Version` catches two edits at the same moment.
- **`GymRepository`**: database access; `existsBySlug` answers "is this link taken?".
- **`GymDtos`**:
  - `GymRequest` is the form sent by setup and settings. It trims text and turns blank optional fields (area, UPI ID) into "nothing". Its labels hold the rules: PIN is 6 digits not starting with 0, UPI ID looks like `name@bank`, link is 3–40 lowercase letters, numbers or hyphens.
  - `GymDto` is what the app sends back; `SlugAvailability` is `{ "available": true }`.
- **`GymService`**:
  - `create`: an owner may have only one gym (409 otherwise), the link must be free ("this link is taken"), the contact phone defaults to the owner's phone, the opening hours are checked and stored as JSON, and the owner is linked to the new gym.
  - `update`: the gym to change is taken **from the sign-in token, never from the request**. That's the multi-gym safety rule: owner A literally can't name gym B. Sending a different link gives "your gym link can't be changed".
  - `slugAvailable`: valid format and not taken.
- **`GymController`**: the doors `POST /api/app/gym`, `PUT /api/app/gym`, `GET /api/app/gym/slug-available`. It checks the caller is an owner first.

### `staff/MeController.java`: "who am I?"
`GET /api/app/me` returns the signed-in staff member and their gym (or `null` before setup). It reads the gym from the database rather than the token, so it's right immediately after setup, even before the token is refreshed. The dashboard asks this first to decide where to send you.

### Tests added in PRD-001
- `PhoneNumbersTest`, `SignupRequestTest`: plain unit tests, no database, run in milliseconds.
- `StaffAuthFlowTest`: drives the real API against the local SQL Server: sign-up cookie flags, duplicate email in any letter case, duplicate phone, 7-character password, same message for wrong email/password, refresh rotation, two devices with sign-out on one, and that the database holds only hashes.
- `OpeningHoursTest`, `GymRequestTest`: the timing, link, PIN and UPI rules, as unit tests.
- `GymFlowTest`: setup without a UPI ID, `/me` before and after setup, a second gym refused, taken link, field errors, settings saving, the locked link, and **gym A's owner can never change gym B**.
- `TestAccounts`: helpers for those tests. Test accounts use emails ending `@test.spotr`, and each test deletes exactly those rows afterwards. **Why:** the tests run on your real local database, so they must clean up only what they created.

### `SpotrApiApplicationTests.java`: the smoke test
`contextLoads()` starts the whole backend, connects to the database and runs migrations. If anything is miswired, this test fails. It's the cheapest way to catch "the app won't even start".

---

## The frontend, file by file (`spotr-web`)

### `package.json`: the frontend's shopping list
Like `pom.xml`, but for JavaScript. `npm install` downloads everything into `node_modules/`.
- `react`, `react-dom`: build and draw the screens.
- `react-router`: shows different screens for different URLs (`/`, `/app`, `/setup`…).
- `@tanstack/react-query`: fetches data from the backend and remembers it, so screens don't refetch the same thing again and again.
- `tailwindcss`: styling with short class names (`bg-ink`, `text-fr`) instead of writing separate CSS files.
- `lucide-react`: the icon set (house, people, rupee…). One library only, so every icon looks alike (added in PRD-001).
- `@fontsource-variable/outfit`, `…/work-sans`: our two fonts, stored with the app instead of loaded from Google. **Why:** faster, works offline, and doesn't share visitors' data with a third party.

### `vite.config.ts`: the dev server's settings
**Vite** runs the frontend while developing and bundles it for production.
- `plugins: [react(), tailwindcss()]`: understand React code and Tailwind classes.
- `proxy: { '/api': 'http://localhost:8080' }`: when the page asks for `/api/...`, Vite quietly forwards it to the backend. **Why:** the browser thinks frontend and backend are the same site, which the login cookie needs.

### `index.html`: the empty page
Has one empty `<div id="root">`. React fills it with everything you see.

### `src/main.tsx`: where React starts
Finds `#root` and draws the `App` component in it. `StrictMode` runs extra checks in development to catch mistakes early.

### `src/App.tsx`: the wiring and the map of URLs
- `QueryClientProvider`: makes React Query available to every screen. `queryClient` is created **outside** the component so it's made once, not on every redraw.
- `AuthProvider`: knows whether someone is signed in (see `features/auth`).
- The routes:

| URL | Shows | Who can see it |
|---|---|---|
| `/` | sends you to `/app` or `/signin` | everyone |
| `/signin`, `/signup` | sign-in, sign-up | signed-out people (signed-in → `/app`) |
| `/setup` | gym setup | signed in, no gym yet (gym → `/app`) |
| `/app`, `/app/more`, `/app/settings/gym` | the dashboard | signed in, with a gym (no gym → `/setup`) |
| anything else | back to `/` | |

- `lazy(() => import(...))` for `/setup` and `/app`: those screens are downloaded only when someone opens them. **Why:** the sign-in page (and later the member pages) stay small and fast on a phone.
- `retry: 1`: a failed request is retried once. Login problems (401) are already handled in `lib/api.ts`.

### `src/lib/api.ts`: the one way to call the backend
```ts
export async function api<T>(path: string, init?: RequestInit): Promise<T>
```
- Adds `/api` in front of the path, sends JSON, and adds `Authorization: Bearer <access token>` when signed in.
- **The access token lives in a plain variable in memory**, not in `localStorage`. **Why:** anything in `localStorage` can be read by any script on the page; memory is cleared when the tab closes, and the HttpOnly cookie brings you back.
- **Silent refresh:** if the server answers 401 (token expired), `api()` calls `refreshSession()` once and retries the request. The user never notices.
- `refreshSession()` makes sure only **one** refresh runs at a time; anyone else who asks waits for the same answer. **Why:** each refresh token works only once, so two refreshes at the same moment would sign the user out.
- Errors become an `ApiError` with `status`, a message and `errors` (field → message), straight from the server's `ProblemDetail`, so forms can show each message under its field.
- `<T>` lets the caller say what shape the answer has, so TypeScript can catch typos.

### `src/lib/validation.ts` and `src/lib/useDebouncedValue.ts`
- `isIndianMobile`, `isEmail`: the same checks the server does, so most mistakes show up before anything is sent. The server still checks everything; these only save a round trip.
- `useDebouncedValue(value, 400)`: gives back the value only after it stops changing for 400ms. Used to check "is this gym link free?" when the owner pauses typing, not on every key.

### `src/components/`: pieces shared by several features
- **`Wordmark`**: the lowercase `spotr.` with the lime dot.
- **`Button`**: 44px tall (big enough for a thumb), three looks: `primary` (lime, one per screen), `secondary`, `ghost`. With `loading` it shows a spinner and can't be pressed twice.
- **`TextField`**: label **above** the input, the input, then the error (red) or a helper line right under it. The input is 16px so iPhones don't zoom in. It links the error to the input (`aria-describedby`) so screen readers read it out. It can show a fixed prefix like `+91` or `/g/`, and a button at the end (show/hide password).

### `src/features/auth/`: signing in
- **`api.ts`**: the TypeScript shapes (`Staff`, `Me`…) and hooks: `useSignup`, `useSignin`, `logout`, and `useMe` (asks `/api/app/me`, remembered for a minute).
- **`useAuth.ts` + `AuthProvider.tsx`**: the "am I signed in?" state: `loading`, `signedIn` or `signedOut`. On page load it tries the refresh cookie once; that's how a reload keeps you signed in. If a refresh fails later, it clears everything and shows sign-in.
- **`guards.tsx`**: small components that sit in front of routes and redirect (signed out → sign-in, no gym → setup, has gym → dashboard), with a spinner while checking and a "try again" if loading fails.
- **`SignUpPage`**, **`SignInPage`**, sharing **`AuthLayout`** (wordmark + title) and **`PasswordField`** (password with a show/hide eye button).
- **`PasswordChecklist`**: ticks "at least 8 characters" and "72 characters or fewer" as you type. Each line has an icon **and** words, never colour alone.
- Wrong email and wrong password show the same message, matching the server.

### `src/features/gym/`: setup and settings
- **`api.ts`**: the `Gym` and `OpeningHours` shapes, `useCreateGym`, `useUpdateGym`, `useSlugAvailable`. After saving, the new gym is put straight into the remembered `/me` answer, so the dashboard updates without reloading.
- **`openingHours.ts`**: day names, a typical starting week (5:30–11:00 and 16:00–22:00, closed sunday), and `hoursProblem()`, the same timing rules as the server.
- **`OpeningHoursEditor`**: one row per day with an open/closed switch, one or two time pickers, "add a second time", and "copy monday to all days".
- **`GymForm`**: **one** form used by both setup and settings (that's the "reuse, don't duplicate" rule). Differences come from `mode`:
  - setup: the link fills itself from the gym name (`Iron House` → `iron-house`) until you edit it, and shows "available." or "this link is taken" as you type;
  - settings: the link is read-only with "to change your link, contact spotr support".
- **`SetupPage`**: after creating the gym it asks for a fresh token (which now includes the gym id), then opens the dashboard.
- **`GymSettingsPage`**: the same form filled with the saved values, plus a "saved" line.

### `src/features/app-shell/`: the dashboard frame
- **`AppShell`**: a 240px sidebar on screens 1024px and wider, a bottom bar below that, and the page in between.
- **`NavItems`**: home · members · fees · check-ins · more. Members, fees and check-ins aren't built yet, so they're dimmed buttons marked `aria-disabled` with a "soon" label, and clicking does nothing. **Why buttons, not hidden:** owners see what's coming, and screen readers announce them as unavailable.
- **`DashboardHome`**: the gym's name, its future public link marked "page coming soon", the "add your UPI ID to collect fees" card while no UPI ID is saved, and the "what's next" line.
- **`MorePage`**: "gym details" (settings) and "sign out of this device".
- **`AppRoutes`**: the `/app/...` pages, kept in one file so they load together lazily.

### `src/index.css`: the look
- `@theme { --color-ink: #0f0f10; ... }`: our design tokens (colours, fonts, corner sizes). Tailwind turns each into classes like `bg-ink` or `text-fr`. **Why:** the brand lives in one place; change a colour here and the whole app follows.
- `:focus-visible { outline: 2px solid ... }`: a lime ring around whatever the keyboard is on. **Why:** people who use a keyboard must see where they are.
- `prefers-reduced-motion`: if the user's device asks for less motion, animations are switched off.

---

## The documents (`docs/`)

| File | What it's for |
|---|---|
| `TASKS.md` | The list of features (PRDs) and their status |
| `prd/PRD-XXX-*.md` | One feature each: requirements, questions and answers, build plan |
| `ARCHITECTURE.md` | Coding rules |
| `THEME.md` | Design rules |
| `SYSTEM_DESIGN.md` | A catalogue of everything that already exists, so nothing is built twice |
| `EXPLAIN.md` | This file |

---

## Build log

Newest at the bottom. Each entry: what was done, and why.

### 1. Project folders and git (2026-12-24)
- Created `C:\Users\NitishHatode\spotr`, started **git** (tracks every change so we can see history and undo), and work on a branch `chore/foundation` instead of `main`. **Why:** `main` should only ever have finished, reviewed work.

### 2. Backend skeleton (2026-12-24)
- Generated `spotr-api` from **start.spring.io** (Spring's official project generator) instead of writing it by hand. **Why:** fewer mistakes, standard layout every Java developer recognises.
- Added `SecurityConfig` (locked by default), `PingController` (health check), and `application.yml` (settings from environment variables).

### 3. Frontend skeleton (2026-12-24)
- Generated `spotr-web` with **Vite's** React + TypeScript template. **TypeScript** is JavaScript with types: it catches mistakes like passing a number where text is expected before the code runs.
- Added React Query, React Router, Tailwind and our two fonts, then wrote the theme tokens and a simple home page.

### 4. Rules and documents (2026-12-24)
- Wrote CLAUDE.md, ARCHITECTURE.md, THEME.md, TASKS.md and the PRD template, so every feature follows the same path: **write it down → question it → plan → approve → build → verify**.

### 5. Database: from PostgreSQL to SQL Server (2026-12-24)
- The plan was PostgreSQL inside **Docker** (a tool that runs programs in small virtual machines). This computer's firmware blocks virtualization, so Docker can't run.
- SQL Server 2022 was already installed, so we used it:
  - Switched on its network access (TCP port 1433), because Java connects over the network, not through the way SSMS connects.
  - Created a separate `spotr` database and a `spotr` login that can only touch that database. **Why:** the same server holds other work databases; spotr must never be able to change them.
  - Swapped the PostgreSQL driver for the SQL Server one in `pom.xml`, and removed Redis (a fast cache) because nothing needs it yet and it also needed Docker.
- Checked it works: the test started the app, Flyway created its history table and ran V1, and the home page showed "api connected".

### 6. PRD-001 grilled (2026-12-24)
- Answered 15 questions about owner sign-up and gym setup (see the Grill log in PRD-001). Nothing built yet: the next step is a build plan that needs approval.

### 7. PRD-001 build plan approved (2026-12-24)
- 12 steps, each with a check, plus 8 decisions (D1–D8) written into PRD-001 §10 and approved by the user.

### 8. PRD-001 backend: settings, tables, errors, phones (2026-12-24)
- Added Spring's JWT starter, the auth settings in `application.yml` (15-minute access, 30-day refresh) and a random `JWT_SECRET` in `.env.local` (never printed, never committed).
- Wrote migration V2 (gyms, staff, refresh tokens). Ran it on the local database and listed the tables and indexes to check.
- Added `common/` (one error format, phone rules) with unit tests.
- Turned on `hibernate.use_nationalized_character_data` so Java text maps to SQL Server's `NVARCHAR` (Unicode, for names in any script) and the schema check matches the migration.

### 9. PRD-001 backend: sign-up, sign-in, refresh, sign-out (2026-12-24)
- Added `staff/` and `auth/` and switched on Spring's JWT checker in `SecurityConfig`.
- 15 backend tests pass against the local SQL Server.

### 10. PRD-001 backend: gym setup, settings and "who am I" (2026-12-24)
- Added `gym/` and `MeController`. 28 backend tests pass; afterwards the `staff`, `gyms` and token tables are empty again, so the tests cleaned up after themselves.

### 11. PRD-001 frontend: sign-in, setup, dashboard (2026-12-24)
- Replaced the ping page with the real app: sign-up, sign-in, gym setup, gym settings, the dashboard frame and home, and a "more" page with sign-out. (`GET /api/ping` still exists on the backend.)
- Extended `lib/api.ts` with the login token and the one-time silent refresh, instead of writing a second API helper.
- Added `lucide-react` for icons (plan decision D6).
- Checked in the browser at 375px and 1280px: a 7-character password refused, checklist ticking, bad PIN and UPI ID showing errors under their fields, reload staying signed in, `/app` before setup going back to setup, finishing setup without a UPI ID, the nudge, adding a UPI ID in settings (nudge gone), disabled nav items doing nothing, sign-out, the wrong-password message, sign-in with a capitalised email, and a silent refresh after swapping in a broken token. The test account was deleted afterwards.
