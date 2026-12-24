# How spotr is built, explained simply

This file explains, in plain language, **every step taken while building spotr**: what each part of the code does and **why** it's written that way. It's written for someone new to programming.

It is updated **at the same time as the code** (rule in [CLAUDE.md](../CLAUDE.md)). Newest steps go at the bottom of the "Build log".

**What is where in this file**
1. The big picture, words you will see, how the project is organised
2. **How login works, end to end**: the two tokens, seven journeys, what is inside a JWT, BCrypt vs SHA-256, the order Spring handles a request in
3. **API reference**: every endpoint with real requests and responses
4. The backend and frontend **file by file**: what each file does and why
5. **Every function, one line each**: a lookup list
6. The documents, and the **build log** (every step taken, newest last)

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

## How login works, end to end

This section follows one owner from "sign up" to "still signed in tomorrow". File names in `code` are explained in detail further down.

### The two "passes" (tokens)

When you sign in, the server gives you **two** things:

| | Access token | Refresh token |
|---|---|---|
| What it is | a **JWT**: a small signed note saying who you are | 32 random bytes, meaningless on their own |
| Lives for | **15 minutes** | **30 days** |
| Where the browser keeps it | in a JavaScript variable (memory) in `lib/api.ts` | in a cookie named `spotr_rt` that JavaScript **can't** read (`HttpOnly`) |
| Sent with | every request to `/api/app/...`, as `Authorization: Bearer <token>` | only requests to `/api/auth/...` (cookie `Path=/api/auth`) |
| What the server stores | **nothing**: it just checks the signature | only a **SHA-256 hash** of it, one row per device in `staff_refresh_tokens` |
| If stolen | useless within 15 minutes | can't be read by scripts; is replaced on every use |

Think of a gym: the **access token** is a day pass the front desk glances at every time you walk in (fast, no lookup). The **refresh token** is your membership card in a locked drawer, used only to print tomorrow's day pass, and swapped for a new card every time it's used.

### Journey 1: signing up

```
 Browser (SignUpPage)                        API (Spring Boot)                         Database
 ─────────────────────                       ─────────────────                         ────────
 1. you press "next"
 2. check(form): quick checks in the page
 3. useSignup → api('/auth/staff/signup')
        POST /api/auth/staff/signup  ─────▶  4. security filter: /api/auth/** is open
        {name,email,phone,password}          5. StaffAuthController.signup
                                                @Valid → SignupRequest rules checked
                                             6. StaffAuthService.signup
                                                - password ≤ 72 bytes?
                                                - PhoneNumbers.normalize → +91…
                                                - email taken? phone taken? ───────▶  SELECT … (existsBy…)
                                                - BCrypt hash the password
                                                - save the Staff row ──────────────▶  INSERT staff
                                             7. sessionFor(staff)
                                                - JwtService.issue  → access token
                                                - RefreshTokenService.issue ───────▶  INSERT staff_refresh_tokens (hash only)
        201 {accessToken, staff}     ◀─────  8. withCookie: Set-Cookie: spotr_rt=…; HttpOnly; Secure; SameSite=Strict; Path=/api/auth
        + cookie saved by the browser
 9. auth.signedIn(accessToken): token kept in memory
10. navigate('/setup') → guard asks GET /api/app/me → gym is null → setup page shows
```

If anything is wrong at step 5 or 6, the API answers `400` or `409` with a `ProblemDetail` body (see "API reference"), and the page shows each message under its field.

### Journey 2: signing in

Same shape as sign-up, but step 6 is `StaffAuthService.signin`:
1. find the staff row by email (lowercased);
2. `passwordEncoder.matches(typedPassword, savedHash)`: BCrypt re-hashes what you typed with the salt stored inside the saved hash and compares;
3. no such email, **or** wrong password → the same `401 "email or password is wrong"`;
4. correct → `sessionFor(staff)`: new access token + new refresh token for this device.

Signing in on your phone and your laptop creates **two** refresh-token rows. They're independent.

### Journey 3: an ordinary request (e.g. loading the dashboard)

```
 GuardedPage → useMe() → api('/app/me')
     GET /api/app/me
     Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOi….Kq3v…
                                       │
                                       ▼
 Spring Security filter chain
   BearerTokenAuthenticationFilter  → takes the token out of the header
   JwtDecoder (HS256 + JWT_SECRET)  → is the signature right? is "exp" in the future?
        no  → 401 (request stops here, controller never runs)
        yes → the request now carries a "Jwt" object with our claims
   authorization rules              → /api/app/** needs scope "staff" (else 403)
                                       │
                                       ▼
 MeController.me(@AuthenticationPrincipal Jwt jwt)
   JwtService.staffId(jwt) → load staff → GymService.find(staff.gymId)
     200 { staff: {...}, gym: {...} | null }
```

The database is **not** asked "is this token valid?". The signature alone proves it, which is why access tokens are fast and why they must be short-lived.

### Journey 4: the access token runs out (silent refresh)

After 15 minutes the access token's `exp` is in the past:

```
 api('/app/me')  ──▶  GET /api/app/me (old token)  ──▶  401
        │
        ▼
 refreshSession()           (only ONE runs at a time; other callers wait for the same answer)
        POST /api/auth/staff/refresh   (browser adds the spotr_rt cookie by itself)
                                         ──▶ RefreshTokenService.consume(raw)
                                               hash it → UPDATE … SET revoked_at = now
                                               WHERE token_hash = ? AND revoked_at IS NULL AND expires_at > now
                                               1 row changed? → it was valid, now used up
                                               0 rows       → 401 "please sign in again"
                                             sessionFor(staff) → new access token + NEW refresh token
        200 {accessToken}  + Set-Cookie: spotr_rt=<new>   ◀──
        │
        ▼
 api() repeats GET /api/app/me with the new token ──▶ 200
```

You never see any of this. If the refresh itself fails (cookie expired after 30 days, or signed out elsewhere), `setOnSessionLost` fires: the token and cached data are cleared, and the guards send you to `/signin`.

**Why only one refresh at a time:** each refresh token works **once**. If two requests both got a 401 and both tried to refresh with the same cookie, the second would be refused and sign you out. So `refreshSession()` keeps the in-flight request in a variable (`refreshing`) and hands it to everyone who asks.

### Journey 5: reloading the page

A reload wipes JavaScript memory, so the access token is gone, but the cookie isn't:
1. `AuthProvider` mounts and calls `restoreOnce()` → `refreshSession()`.
2. Cookie valid → new access token → status `signedIn`. Cookie missing or dead → status `signedOut`.
3. While this runs, the guards show a spinner, so the page never flashes the sign-in screen by mistake.

`restoreOnce` keeps the promise in a variable so React's development double-run (StrictMode) doesn't refresh twice.

### Journey 6: after gym setup

The access token carries `gymId`, and a brand-new owner has no gym, so their first token has none. So after `POST /api/app/gym` succeeds, `SetupPage` calls `refreshSession()` once more, and the new token includes `gymId`. From then on, `PUT /api/app/gym` reads the gym **from the token**, never from the request, so owner A can never touch gym B.

### Journey 7: signing out

`MorePage` → `signOut()` → `POST /api/auth/staff/logout` (cookie attached) → `RefreshTokenService.revoke` marks **this device's** row revoked → the response sets `spotr_rt` to empty with `Max-Age=0` (the browser deletes it) → the page clears the access token and all cached data → `/signin`. Other devices keep working until their own tokens run out or are used.

### Inside a JWT

A JWT is three pieces of text joined by dots:

```
eyJhbGciOiJIUzI1NiJ9 . eyJzdWIiOiI3ZjNj…IiwiZXhwIjoxNzk4MTAwOTAwfQ . Kq3vX9…
      header                          payload                         signature
```

The first two pieces are just **base64url** (a way of writing data with safe characters). Anyone can decode them; it's **not** encryption. Decoded, a spotr token looks like:

```json
// header
{ "alg": "HS256" }

// payload ("claims")
{
  "sub":   "7f3c2a10-…",     // subject: the staff member's id
  "iat":   1798100000,       // issued at (seconds since 1970, UTC)
  "exp":   1798100900,       // expires at: iat + 15 minutes
  "scope": "staff",          // what kind of user: lets them into /api/app/**
  "role":  "OWNER",          // what they may do there
  "gymId": "a91e4b22-…"      // their gym (missing until setup is done)
}
```

The **signature** is `HMAC-SHA256(header + "." + payload, JWT_SECRET)`: a fingerprint that only someone who knows the secret can make.

How the server checks one (`JwtDecoder`, built in `SecurityConfig`):
1. Split it at the dots.
2. Recompute the signature from the header + payload with our secret.
3. Different from the one on the token? Someone edited it → `401`.
4. `exp` in the past? → `401`.
5. Otherwise trust every claim in it.

So someone can **read** their own token, but can't **change** `gymId` to another gym's: the signature would no longer match. Because tokens can be read, **we never put secrets in them** (no password, no phone).

`JWT_SECRET` (32 random bytes in `.env.local`) is the only thing that makes signatures unforgeable. If it ever leaked, change it: every existing access token stops working at once, and everyone silently refreshes.

### Passwords vs refresh tokens: BCrypt vs SHA-256

Both are stored "hashed" (turned into a one-way fingerprint), but differently, on purpose:

| | Passwords | Refresh tokens |
|---|---|---|
| Hash | **BCrypt** (`PasswordEncoder`) | **SHA-256** (`RefreshTokenService.hash`) |
| Speed | deliberately **slow** (about 0.1 s) | very fast |
| Salt | yes, random per password, stored inside the hash (`$2a$10$<salt><hash>`) | not needed |
| Why | people pick guessable passwords; slowness makes trying millions of guesses impractical, and the salt means two people with the same password get different hashes | the token is 256 random bits, so there's nothing to guess; a fast hash is enough and keeps every refresh quick |

Either way, someone who copies the database can't sign in as anyone.

### How Spring handles every request (the order of things)

```
request
  → CORS check (SecurityConfig.corsConfigurationSource)
  → security filters: read Bearer token → JwtDecoder → URL rules       (401 / 403 stop here)
  → DispatcherServlet picks the controller method from @PostMapping/@GetMapping
  → @Valid runs the request record's rules                             (400 with errors{} on failure)
  → controller → service (@Transactional: all database changes in one go, undone if it fails)
       → repository → SQL Server
  → any exception thrown on the way → ApiExceptionHandler → ProblemDetail JSON
response
```

---

## API reference

Every door the backend offers, with **real** requests and responses (captured from the running API on 2026-12-24; long tokens and ids shortened). The web app always calls these through `api()` in `lib/api.ts`, which adds `/api` in front.

### How errors look (all endpoints)
Every error the app expects comes back in one shape, `ProblemDetail`:
```json
{ "status": 409, "title": "Conflict",
  "detail": "an account with this email already exists",
  "errors": { "email": "an account with this email already exists" } }
```
- `detail`: the sentence to show above the button.
- `errors`: only present when the problem belongs to specific fields; one message per field, shown under that field.

The one exception: a missing, broken or expired **access token** gives `401` with **no body**, only a header `WWW-Authenticate: Bearer …`. That's Spring's JWT checker answering before our code runs. The web app reacts by refreshing (Journey 4).

| Status | Means |
|---|---|
| `200` OK / `201` Created / `204` No Content | it worked (201: something new was made; 204: nothing to send back) |
| `400` Bad Request | the input breaks a rule (see `errors`) |
| `401` Unauthorized | not signed in, or the sign-in is no longer valid |
| `403` Forbidden | signed in, but not allowed (e.g. not the owner) |
| `404` Not Found | the thing doesn't exist (or isn't yours) |
| `409` Conflict | it clashes with something that already exists (taken email, taken link) |

### `POST /api/auth/staff/signup`: create an owner account
Open to everyone. Body:
```json
{ "name": "Asha", "email": "asha@example.com", "phone": "98765 11111", "password": "password123" }
```
`201`:
```http
Set-Cookie: spotr_rt=<random>; Path=/api/auth; Max-Age=2592000; Secure; HttpOnly; SameSite=Strict
```
```json
{ "accessToken": "eyJhbGciOiJIUzI1NiJ9.eyJzdWIi….Kq3v…",
  "staff": { "id": "212e1ab2-…", "name": "Asha", "email": "asha@example.com",
             "phone": "+919876511111", "role": "OWNER" } }
```
(`Max-Age=2592000` seconds = 30 days. The phone comes back normalised to `+91…`.)

Errors:
- `400` all field problems at once:
  ```json
  { "status": 400, "detail": "please fix the highlighted fields",
    "errors": { "name": "enter your name", "email": "enter a valid email",
                "phone": "enter a 10-digit indian mobile number", "password": "use 8 to 72 characters" } }
  ```
- `400` `errors.password`: "that password is too long, try fewer special characters" (over 72 bytes).
- `409` `errors.email`: "an account with this email already exists" (any letter case).
- `409` `errors.phone`: "this number is already on another account".

### `POST /api/auth/staff/signin`: sign in
Body: `{ "email": "asha@example.com", "password": "password123" }`
`200`: same body and cookie as sign-up.
Errors: `400` if a field is blank; `401` `{ "detail": "email or password is wrong" }` for a wrong email **or** a wrong password.

### `POST /api/auth/staff/refresh`: swap the cookie for a new access token
No body; the browser sends the `spotr_rt` cookie by itself.
`200`: same body as sign-in, plus a **new** cookie (the old one is now used up).
Error: `401` `{ "detail": "please sign in again" }` if the cookie is missing, unknown, expired, revoked or already used.

### `POST /api/auth/staff/logout`: sign out this device
No body; uses the cookie. Always `204`, with
```http
Set-Cookie: spotr_rt=; Path=/api/auth; Max-Age=0; Secure; HttpOnly; SameSite=Strict
```
(`Max-Age=0` tells the browser to delete the cookie.) Refreshing with the old cookie afterwards gives `401 "please sign in again"`.

### `GET /api/app/me`: who am I?
Needs `Authorization: Bearer <access token>`.
`200` before setup:
```json
{ "staff": { "id": "212e1ab2-…", "name": "Asha", "email": "asha@example.com", "phone": "+919876511111", "role": "OWNER" },
  "gym": null }
```
After setup, `gym` is the same object `POST /api/app/gym` returns.
Errors: `401` (no or bad token, no body).

### `POST /api/app/gym`: set up the gym (once)
Needs an owner's token. Body (blank `area` and `upiId` are fine; `contactPhone` left out means "use my phone"):
```json
{ "name": "Iron House", "slug": "iron-house", "addressLine": "12 MG Road", "area": "", "city": "Pune",
  "pincode": "411001", "upiId": "",
  "openingHours": {
    "mon": { "open": true, "ranges": [ { "from": "05:30", "to": "11:00" }, { "from": "16:00", "to": "22:00" } ] },
    "tue": { "open": false }, "wed": { "open": false }, "thu": { "open": false },
    "fri": { "open": false }, "sat": { "open": false }, "sun": { "open": false } } }
```
`201`:
```json
{ "id": "c06e731d-…", "name": "Iron House", "slug": "iron-house", "addressLine": "12 MG Road", "area": null,
  "city": "Pune", "pincode": "411001", "upiId": null, "contactPhone": "+919876511111", "timezone": "Asia/Kolkata",
  "openingHours": { "mon": { "open": true, "ranges": [ … ] }, "tue": { "open": false, "ranges": [] }, … } }
```
Blank optional fields come back as `null`; closed days come back with `"ranges": []`.
Errors:
- `400` field rules: `errors.name`, `errors.slug` ("use 3 to 40 lowercase letters, numbers or hyphens" / "pick a link for your gym"), `errors.pincode` ("enter a 6-digit PIN code"), `errors.upiId` ("enter a UPI ID like yourgym@okaxis"), `errors.openingHours` (e.g. "the times on monday overlap").
- `403` "only the gym owner can do this".
- `409` `errors.slug`: "this link is taken"; `409` "your gym is already set up".

After this succeeds, the web app calls `/refresh` so its next token carries `gymId` (Journey 6).

### `PUT /api/app/gym`: change gym details
Needs an owner's token **that carries `gymId`**. Same body as setup; `slug` may be left out, and if sent must be the current one.
`200`: the updated gym (same shape as above).
Errors:
- `400` same field rules as setup; `errors.slug`: "your gym link can't be changed" if a different link is sent.
- `403` not the owner.
- `404` "set up your gym first" (token has no `gymId`).

Which gym gets changed is taken **only** from the token's `gymId`.

### `GET /api/app/gym/slug-available?slug=iron-house`: is this link free?
Needs a staff token. `200` `{ "available": true }` or `{ "available": false }` (also `false` for a badly formed link).

### System doors
- `GET /api/ping` → `{ "app": "spotr", "status": "ok", "time": "…" }`: is the API alive? Open to everyone.
- `GET /actuator/health` → `{ "status": "UP" }`: Spring's own health check (also checks the database). Open to everyone.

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
  - `List<@Valid TimeRange>`: the `@Valid` sits on the **items** of the list, telling the checker "look inside each time range too". (Putting it on the list itself also worked but is deprecated.)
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
- `OpeningHoursTest`, `GymRequestTest`: the timing, link, PIN and UPI rules, as unit tests, including that a bad time like `25:00` inside a range is caught.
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

## Every function, one line each

A lookup list: every function and method written so far, what it does, and where it lives. The file-by-file sections above explain the *why*; this is the quick index. (Getters like `getName()` that only return a field are left out.)

### Backend (`spotr-api/src/main/java/com/spotr/…`)

**`SpotrApiApplication`**
- `main(args)`: starts the whole backend.

**`web/PingController`**
- `ping()`: answers `GET /api/ping` with `{app, status, time}`.

**`config/SecurityConfig`**
- `securityFilterChain(http)`: the rules: CSRF off, stateless, `/api/auth/**` + ping + health open, `/api/app/**` needs `scope=staff`, JWT checking switched on.
- `passwordEncoder()`: provides BCrypt for hashing and checking passwords.
- `jwtKey(secret)`: turns `JWT_SECRET` (base64) into a signing key; refuses to start if it's under 32 bytes.
- `jwtEncoder(key)`: the tool that **signs** new tokens (used by `JwtService.issue`).
- `jwtDecoder(key)`: the tool that **checks** incoming tokens (used by Spring on every request).
- `corsConfigurationSource(origins)`: which other web addresses may call the API (the Vite dev server).

**`common/ApiException`**
- `new ApiException(status, field, message)`: an expected error; `field` says which form field it belongs under (or null).
- `badRequest(field, msg)` → 400, `unauthorized(msg)` → 401, `notFound(msg)` → 404, `conflict(field, msg)` → 409: short ways to make one.
- `status()`, `field()`: read them back (used by the handler).

**`common/ApiExceptionHandler`** (runs whenever a controller throws)
- `handleApi(ex)`: our own `ApiException` → `ProblemDetail` with `detail`, plus `errors.{field}` when there is a field.
- `handleInvalid(ex)`: failed `@Valid` checks → `400` with **every** bad field in `errors` (first message per field).
- `handleUnreadable(ex)`: body that isn't valid JSON → `400 "that request couldn't be read"`.
- `handleDuplicate(ex)`: the database refused a duplicate (unique index) → `409 "that already exists"`. A backstop for two identical requests at the same instant.

**`common/PhoneNumbers`**
- `isValid(raw)`: is it an Indian mobile (10 digits starting 6–9; spaces, dashes, `+91`/`91` allowed)?
- `normalize(raw)`: returns `+91XXXXXXXXXX`, or throws if not valid.
- `tenDigits(raw)` (private): strips everything but digits, drops a leading `91`, returns the 10 digits or null.

**`common/IndianMobile`**
- `@IndianMobile`: put on a request field to check it's an Indian mobile.
- `Validator.isValid(value, ctx)`: does the check with `PhoneNumbers.isValid`; empty passes (use `@NotBlank` to require it).

**`staff/Staff`** (entity, table `staff`)
- `new Staff(name, email, phone, passwordHash, role)`: the only way to create one, so it's never half-filled.
- `joinGym(gymId)`: links the owner to their gym at setup.

**`staff/StaffRepository`** (Spring Data writes the SQL from the method name)
- `findByEmail(email)`: the staff row for this email, if any.
- `existsByEmail(email)`, `existsByPhone(phone)`: is it taken?
- (inherited) `save`, `findById`.

**`staff/StaffDto`**
- `from(staff)`: copies the safe fields (no password hash) into what the web app receives.

**`staff/MeController`**
- `me(jwt)`: `GET /api/app/me`; loads the staff by the token's id and their gym from the database.

**`auth/JwtService`**
- `issue(staff)`: builds the claims (`sub`, `iat`, `exp` = now + 15 min, `scope`, `role`, `gymId` if any), signs with HS256, returns the token text.
- `staffId(jwt)`: the staff id from a checked token (`sub`).
- `gymId(jwt)`: the gym id from a checked token, or null before setup.
- `role(jwt)`: `"OWNER"` (later also trainers).

**`auth/RefreshToken`** (entity, table `staff_refresh_tokens`)
- `new RefreshToken(staffId, tokenHash, expiresAt)`: one signed-in device.
- `getStaffId()`: whose token it is.

**`auth/RefreshTokenRepository`**
- `findByTokenHash(hash)`: the row for a token.
- `revokeIfActive(hash, now)`: in **one** SQL statement, marks the token used **only if** it's still unused and unexpired; returns 1 if it did, 0 if not.

**`auth/RefreshTokenService`**
- `ttl()`: 30 days (from `spotr.auth.refresh-ttl`), used for the cookie's `Max-Age`.
- `issue(staffId)`: makes 32 random bytes, saves their hash with a 30-day expiry, returns the raw token (for the cookie).
- `consume(raw)`: uses a token up (via `revokeIfActive`) and returns whose it was; otherwise `401 "please sign in again"`.
- `revoke(raw)`: sign-out for this device; silently does nothing for an unknown token.
- `hash(raw)`: SHA-256 of the token, as 64 hex characters.

**`auth/AuthDtos`**
- `SignupRequest(...)`: sign-up body; its compact constructor trims the name and lowercases the email **before** the rules are checked.
- `SigninRequest(...)`: sign-in body; lowercases the email.
- `AuthResponse(accessToken, staff)`: what sign-up/sign-in/refresh send back.
- `Session(body, refreshToken)`: the response body plus the raw refresh token, passed from service to controller so the controller can set the cookie.

**`auth/StaffAuthService`**
- `signup(req)`: byte-length check, normalise phone, duplicate checks, BCrypt hash, save, then `sessionFor`.
- `signin(req)`: find by email, `matches` the password, same 401 for both failures, then `sessionFor`.
- `refresh(rawToken)`: `consume` the old token, load the staff, `sessionFor` (new access **and** refresh token).
- `logout(rawToken)`: `revoke` it.
- `sessionFor(staff)` (private): one place that makes the access token + refresh token pair.

**`auth/StaffAuthController`**
- `signup(req)`, `signin(req)`, `refresh(cookie)`, `logout(cookie)`: the four `/api/auth/staff/*` doors; `@Valid` checks bodies, `@CookieValue` reads `spotr_rt`.
- `withCookie(status, session)` (private): the response with the body and the `Set-Cookie` header.
- `cookie(value, maxAge)` (private): builds the cookie with `HttpOnly`, `Secure`, `SameSite=Strict`, `Path=/api/auth`.

**`gym/OpeningHours`** (record: `mon`…`sun`)
- `Day(open, ranges)`: one weekday; a missing `ranges` becomes an empty list.
- `TimeRange(from, to)`: `"HH:mm"` text, checked by a pattern.
- `problem()`: returns the first rule broken ("add opening times for monday", "use at most two time ranges on…", "…closing time must be after opening time", "the times on … overlap") or null.
- `tidy()`: a copy where closed days have no ranges.
- `t(day)`, `days()` (private): helpers for `tidy` and `problem` (the latter pairs each day with its name, in week order).

**`gym/Gym`** (entity, table `gyms`)
- `new Gym(slug)`: the link is set once, here; there's no setter.
- `setDetails(...)`: sets everything else (name, address, UPI, phone, hours JSON).

**`gym/GymRepository`**
- `existsBySlug(slug)`: is this link taken?

**`gym/GymDtos`**
- `GymRequest(...)`: setup/settings body; its compact constructor trims everything, lowercases the slug, and turns blanks into null.
- `clean(s)` (private): trim, blank → null.
- `GymDto(...)`: the gym as the web app sees it. `SlugAvailability(available)`: `{available}`.

**`gym/GymService`**
- `create(staffId, req)`: one gym per owner, slug required and free, `apply` the details, save, `joinGym`.
- `update(gymId, req)`: loads the gym by the **token's** gym id, refuses a different slug, `apply`.
- `find(gymId)`: the gym as a `GymDto`, or empty.
- `slugAvailable(slug)`: well-formed and not taken.
- `apply(gym, req, defaultPhone)` (private): checks the opening hours, picks the contact phone, stores the hours as JSON.
- `toDto(gym)` (private): entity → `GymDto`, reading the hours back from JSON.

**`gym/GymController`**
- `create(jwt, req)`: `POST /api/app/gym`.
- `update(jwt, req)`: `PUT /api/app/gym`; 404 if the token has no gym yet.
- `slugAvailable(slug)`: `GET /api/app/gym/slug-available`.
- `requireOwner(jwt)` (private): 403 unless the token's role is `OWNER`.

### Frontend (`spotr-web/src/…`)

**`main.tsx`**: finds `#root` and draws `<App />` inside `StrictMode`.

**`App.tsx`**
- `App()`: providers (React Query, `AuthProvider`, router) and the route table; `/setup` and `/app/*` are loaded lazily.

**`lib/api.ts`**
- `ApiError`: an error with `status`, `message` (the `detail`) and `errors` (field → message).
- `setAccessToken(token)`: store or clear the access token in memory.
- `setOnSessionLost(fn)`: register what to do when a refresh fails mid-use (`AuthProvider` uses it).
- `refreshSession()`: `POST /auth/staff/refresh`; stores the new token; parallel calls share one request.
- `api(path, init, retry)`: the one request function: adds `/api`, JSON header and Bearer token; on 401 refreshes once and retries; throws `ApiError` on failure; returns nothing for `204`.
- `toApiError(res)` (private): reads a `ProblemDetail` body into an `ApiError` (falls back to "that didn't go through. try again?").

**`lib/validation.ts`**
- `isIndianMobile(raw)`: same rule as `PhoneNumbers.isValid`.
- `isEmail(raw)`: "something@something.something".

**`lib/useDebouncedValue.ts`**
- `useDebouncedValue(value, ms)`: the value once it's stopped changing for `ms`.

**`components/`**
- `Wordmark({ size })`: `spotr.` in Outfit with the lime dot.
- `Button({ variant, loading, … })`: 44px button; spinner and no clicks while `loading`.
- `TextField({ label, error, helper, prefix, suffix, … })`: label, input, then error or helper; links them for screen readers with `useId`.

**`features/auth/api.ts`**
- `post(body)` (private): makes a `POST` request with a JSON body.
- `useSignup()`, `useSignin()`: mutations that call sign-up / sign-in.
- `logout()`: calls the logout door.
- `useMe(enabled)`: query `['me']` → `GET /app/me`, remembered for 60 seconds.

**`features/auth/useAuth.ts`**
- `AuthContext`: where `AuthProvider` puts the sign-in state.
- `useAuth()`: read it (`status`, `signedIn`, `signOut`); errors if used outside the provider.

**`features/auth/AuthProvider.tsx`**
- `restoreOnce()` (module): refresh once per page load, shared even if React runs the effect twice.
- `AuthProvider({ children })`: holds `status`; on mount restores the session and registers `setOnSessionLost`.
  - `signedIn(token)`: store the token, status → `signedIn`.
  - `signOut()`: call logout, then clear the token and all cached data, status → `signedOut`.

**`features/auth/guards.tsx`**
- `FullPageSpinner()`: a centred spinner with "loading" for screen readers.
- `LoadFailed({ retry })` (private): "that didn't go through. try again?" with a button.
- `RootRedirect()`: `/` → `/app` or `/signin`.
- `RequireSignedOut()`: lets signed-out people through; others → `/app`.
- `RequireSignedIn({ gym })`: needs a sign-in, loads `/me`, then `gym="none"` (setup) or `gym="required"` (dashboard) decides between showing the page and redirecting.

**`features/auth/` pages and pieces**
- `AuthLayout({ title, children })`: wordmark + title column.
- `PasswordField({ label, error, … })`: `TextField` with a show/hide eye button (`aria-pressed`).
- `PasswordChecklist({ password })`: the two rules, ticked live with icon + words.
- `SignUpPage()`: `check(form)` (same rules as the API) → `useSignup` → `signedIn` → `/setup`; server field errors go under fields. `set(key)` updates one field.
- `SignInPage()`: blank checks → `useSignin` → `signedIn` → `/app`; a failure shows the server's sentence.

**`features/gym/api.ts`**
- `DAY_KEYS`, types `Gym`, `GymInput`, `OpeningHours`, `SLUG_PATTERN`: shapes and the link rule.
- `useStoreGym()` (private): writes a saved gym into the cached `['me']` answer.
- `useCreateGym()`, `useUpdateGym()`: `POST` / `PUT /app/gym`, then `useStoreGym`.
- `useSlugAvailable(slug, enabled)`: query `['gym','slug-available',slug]`, only for well-formed links.

**`features/gym/openingHours.ts`**
- `DAY_NAMES`: `mon` → "monday", ….
- `DEFAULT_HOURS`: mon–sat 05:30–11:00 and 16:00–22:00, sunday closed.
- `hoursProblem(hours)`: the same checks as `OpeningHours.problem()`, returns a message or `''`.

**`features/gym/OpeningHoursEditor.tsx`**
- `OpeningHoursEditor({ value, onChange, error })`: the 7 rows; `setDay` updates one day, `copyMondayToAll` copies monday everywhere.
- `DayRow({ name, day, onChange })` (private): switch (`role="switch"`), time ranges, "add a second time", remove button; `setRange` changes one time range, `toggle` opens with one default range or closes and clears.
- `TimeInput({ label, value, onChange })` (private): a 44px `<input type="time">`.

**`features/gym/GymForm.tsx`**
- `suggestSlug(name)` (private): "Iron House!" → "iron-house".
- `check(values, mode)` (private): all field rules, same as the API.
- `GymForm({ mode, initial, … })`: the shared setup/settings form. Keeps `slugTouched` (stop auto-filling once the owner edits the link), asks `useSlugAvailable` 400ms after typing stops, shows "available." / "checking…" / "this link is taken", and in settings sends no slug.
- `Section({ title, children })` (private): a titled group of fields.

**`features/gym/SetupPage.tsx`**
- `SetupPage()`: `GymForm` in setup mode, starting with the owner's phone and `DEFAULT_HOURS`; `submit` creates the gym, refreshes the token (to get `gymId`), opens `/app`.

**`features/gym/GymSettingsPage.tsx`**
- `GymSettingsPage()`: `GymForm` in settings mode filled from `/me`; `submit` updates and shows "saved".

**`features/app-shell/`**
- `AppShell()`: sidebar (≥1024px) or header + bottom nav, with the page (`<Outlet />`) in the middle.
- `NavItems({ layout })`: draws `ITEMS`; items with a `to` are links (lime when active, "more" also lights up on settings pages); items without one are `aria-disabled` buttons with "soon".
- `DashboardHome()`: gym name, `/g/<slug>` + "page coming soon", the UPI card while `upiId` is null, the "what's next" line.
- `MorePage()`: "gym details" link; `handleSignOut` signs out and goes to `/signin`.
- `AppRoutes()`: the `/app/...` routes inside `AppShell`.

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

### 12. PRD-001 done (2026-12-24)
- The user tried the app and confirmed PRD-001 as Done. Next up: PRD-002 (plans and members), which needs grilling first.

### 13. EXPLAIN.md: login walkthrough, API reference, function index (2026-12-24)
- Added "How login works, end to end" (the two tokens, seven journeys from sign-up to sign-out, what is inside a JWT, BCrypt vs SHA-256, how Spring handles a request), an "API reference" with real requests and responses captured from the running API, and "Every function, one line each".
- Docs only; no code changed.

### 14. Small fix: validation label on opening-hour ranges (2026-12-24)
- Moved `@Valid` from the list to its items (`List<@Valid TimeRange>`) in `OpeningHours.Day`, which removes a deprecation warning from Hibernate Validator. Added a test proving a bad time inside a range is still caught. 29 backend tests pass.
