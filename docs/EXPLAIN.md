# How spotr is built, explained simply

This file explains, in plain language, **every step taken while building spotr**: what each part of the code does and **why** it's written that way. It's written for someone new to programming.

It is updated **at the same time as the code** (rule in [CLAUDE.md](../CLAUDE.md)). Newest steps go at the bottom of the "Build log".

**What is where in this file**
1. The big picture, words you will see, how the project is organised
2. **How login works, end to end**: the two tokens, seven journeys, what is inside a JWT, BCrypt vs SHA-256, the order Spring handles a request in
3. **API reference**: every endpoint with real requests and responses
4. The backend **file by file** (PRD-001), then **PRD-002 backend** (plans, members, the status SQL), then the frontend: what each file does and why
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

## PRD-002 backend: plans, members and memberships

This part of spotr is about three things and how they connect:

```
 plans                    memberships                           members
 ─────                    ───────────                           ───────
 "monthly ₹1,200"  ◀───── member X on "monthly"            ─────▶ Asha, +91 98765…
 "quarterly ₹3,300"       15 jan – 14 feb 2027, ₹1,200
                          (copies of the plan's name,
                           price, duration at that time)
```

- A **plan** is a product the gym sells.
- A **member** is a person.
- A **membership** is "this person on this plan for these dates". A member collects memberships over time (every renewal is a new row), so their history is never overwritten.
- **Status** (active / expiring / expired / no plan) is **never stored**. It's worked out from the latest membership's end date and today's date every time it's asked for. A stored status would be wrong the morning after it was saved.

### `db/migration/V3__plans_members_memberships.sql`: the three tables

**`plans`**
| Column | Type | Why |
|---|---|---|
| `id` | `UNIQUEIDENTIFIER` default `NEWSEQUENTIALID()` | unguessable id; "sequential" keeps new rows at the end of the index, which is faster to insert |
| `gym_id` | `UNIQUEIDENTIFIER` → `gyms.id` | **tenancy**: every row belongs to one gym (foreign key = the database refuses a gym id that doesn't exist) |
| `name` | `NVARCHAR(40)` | `N` = Unicode, so names in any script work |
| `duration_count`, `duration_unit` | `SMALLINT`, `NVARCHAR(10)` | "3" + "MONTHS". `SMALLINT` holds up to 32,767, plenty for 365 |
| `price_minor` | `BIGINT` | money in **paise** (₹1,200 → 120000). Whole numbers never have rounding errors; decimals (`FLOAT`) do |
| `archived` | `BIT` default 0 | 0/1 flag. We archive instead of delete (grill Q7) |
| `created_at`, `updated_at`, `version` | | when it was made/changed; `version` catches two edits at once |

Two **CHECK constraints** make the database itself refuse bad data, even if a bug in Java let it through:
```sql
CONSTRAINT ck_plans_duration CHECK ((duration_unit = 'DAYS' AND duration_count BETWEEN 1 AND 365)
                                 OR (duration_unit = 'MONTHS' AND duration_count BETWEEN 1 AND 24)),
CONSTRAINT ck_plans_price CHECK (price_minor BETWEEN 0 AND 100000000)   -- ₹0 to ₹10,00,000
```

Indexes (an index is like the index at the back of a book: the database jumps straight to matching rows instead of reading the whole table):
```sql
CREATE INDEX ix_plans_gym ON plans (gym_id);                                   -- "all plans of gym X"
CREATE UNIQUE INDEX ux_plans_gym_name ON plans (gym_id, name) WHERE archived = 0;
```
The second is a **filtered unique index**: "within one gym, no two *active* plans share a name". The `WHERE archived = 0` means archived plans are left out, so you can archive "monthly" and create a new "monthly". The database's collation is case-insensitive, so "Monthly" and "monthly" count as the same name.

**`members`**
| Column | Type | Why |
|---|---|---|
| `gym_id` | → `gyms.id` | tenancy |
| `name` | `NVARCHAR(60)` | |
| `phone` | `NVARCHAR(16)` | always `+91XXXXXXXXXX` (normalised by `PhoneNumbers`), so "the same number" is a plain equality |
| `gender` | `NVARCHAR(12) NULL` + `CHECK (gender IN ('MALE','FEMALE','OTHER','UNSPECIFIED'))` | optional; the check stops typos like "Male " |
| `date_of_birth` | `DATE NULL` | a calendar date, no time or time zone |
| `emergency_phone`, `notes` | `NVARCHAR … NULL` | optional (`NULL` = "not filled in") |
| `archived`, timestamps, `version` | | as in `plans` |

```sql
CREATE UNIQUE INDEX ux_members_gym_phone ON members (gym_id, phone);    -- one member per phone per gym (Q6)
CREATE INDEX ix_members_gym_name ON members (gym_id, archived, name);  -- the member list: gym X, not archived, by name
```
`ux_members_gym_phone` is **not** filtered: archived members keep their number reserved, so the owner restores them instead of creating a duplicate person. The same phone at another gym is fine because the index is on `(gym_id, phone)`, not `phone` alone.

**`memberships`**
| Column | Type | Why |
|---|---|---|
| `gym_id`, `member_id`, `plan_id` | foreign keys | whose, who, which plan |
| `plan_name`, `duration_count`, `duration_unit`, `price_minor` | copies | a **snapshot** of the plan when the member joined. Editing the plan later changes only new memberships (grill Q3): Asha who paid ₹1,200 stays ₹1,200 in history |
| `start_date`, `end_date` | `DATE` | the gym's local dates; `end_date` is **inclusive** (the member can train on it) |
| `created_by` | → `staff.id` | who added it (for later: "who gave this discount?") |

```sql
CONSTRAINT ck_memberships_dates CHECK (end_date >= start_date)
CREATE INDEX ix_memberships_gym_member_end ON memberships (gym_id, member_id, end_date DESC);
```
That index is built for exactly one question, asked for every member on every list: "**this member's latest membership**". Because rows are stored sorted by `end_date` newest-first per member, the database reads the first matching row and stops.

### `config/TimeConfig.java`: where "today" comes from
- `GYM_ZONE = Asia/Kolkata`. **Why a constant:** every gym is in India for now (`gyms.timezone` is fixed at setup). Reading the gym row on every request just to learn "Asia/Kolkata" would be wasted work; the comment marks it as a shortcut to revisit if gyms abroad ever join.
- `clock()` bean: the app's clock (`Clock.systemUTC()`). Services take the `Clock` instead of calling `LocalDate.now()` themselves. **Why:** a test can give them a fixed clock and know exactly what "today" is.
- `gymToday(clock)`: `LocalDate.ofInstant(clock.instant(), GYM_ZONE)`, i.e. "what date is it in India right now". At 11 pm UTC on 14 Feb it's already 15 Feb in India; using the UTC date would mark plans expired a day late. That's why ARCHITECTURE.md says membership dates never come from a UTC timestamp.

### `auth/JwtService.java` (two helpers added, reused by every `/api/app` controller)
- `requireOwner(jwt)`: reads the `role` claim; anything but `OWNER` → `403 "only the gym owner can do this"`. It used to be a private method inside `GymController`; now `PlanController` and `MemberController` need it too, so it moved here instead of being copied (SYSTEM_DESIGN.md: reuse, don't duplicate).
- `requireGymId(jwt)`: the token's `gymId`, or `404 "set up your gym first"` if there is none. Every gym-owned endpoint starts with this, which is how **tenancy** works: the gym is always the caller's own, read from their signed token, never from the URL or body.

### `plan/DurationUnit.java`
An `enum` (a fixed list of allowed values): `DAYS` (max 365) and `MONTHS` (max 24). Java won't compile code that uses a value outside the list, and JSON with `"durationUnit":"WEEKS"` is rejected with a 400 before our code runs.

### `member/MembershipDates.java`: the date rules, as pure functions
"Pure" = no database, no clock, same inputs always give the same output. That's why it can be tested with exact dates in milliseconds.
- `endDate(start, count, unit)`:
  ```java
  LocalDate next = unit == MONTHS ? start.plusMonths(count) : start.plusDays(count);
  return next.minusDays(1);
  ```
  "Monthly from 15 Jan" means up to and including 14 Feb, so we go to the same date next month and step back a day. `plusMonths` handles short months: 31 Jan + 1 month has no 31 Feb, so Java lands on 28 Feb (29 in a leap year); minus a day gives 27 Feb (28). Days work the same way: a 7-day pass from the 15th ends on the 21st (15, 16 … 21 is 7 days).
- `defaultStart(today, latestEnd)`: where the start box begins. No plan or an expired plan → today. A plan still running → the day after it ends, so a renewal never overlaps.
- `startProblem(start, today, latestEnd)`: returns a message or `null`:
  1. if there is a current plan and the new start isn't **after** its end → "start after the current plan ends" (grill Q11: no overlaps);
  2. if the start is more than 30 days after the default → "pick a start date within 30 days" (grill Q5: catches typos like the wrong year);
  3. past dates are deliberately allowed, so gyms can bring members over from a paper register with their real start dates.

**Tests:** `MembershipDatesTest` checks 15 Jan + 1/3/12 months, 31 Jan + 1 month in a normal and a leap year, 29 Feb + 12 months, 1/7/365-day plans, every default-start case and every start-date rule.

### `plan/`: plans, layer by layer
Every feature follows the same four layers. Each layer has one job, which is why the code is split into these files:

```
PlanController   HTTP in/out: URL, JSON, @Valid, "who is calling"     (knows nothing about SQL)
      ↓
PlanService      the rules: unique names, limits, archive/restore      (knows nothing about HTTP)
      ↓
PlanRepository   the queries                                           (knows nothing about rules)
      ↓
Plan (entity)    one row of the plans table as a Java object
```

**`Plan.java` (entity):** maps the `plans` table. Things worth noticing:
- `@Column(name = "gym_id", updatable = false)`: once a plan belongs to a gym, Hibernate will never write a different `gym_id`, even by mistake.
- `durationCount` is a Java `short` because the column is `SMALLINT`; Hibernate checks at startup (`ddl-auto: validate`) that Java types match the columns, and an `int` would fail that check.
- `@Enumerated(EnumType.STRING)`: the unit is saved as the text `"MONTHS"`, not as a number. If someone ever reorders the enum, saved data still means the same thing.
- There are no public setters: only `setDetails(...)` and `setArchived(...)`, which only `PlanService` (same package) can call. All changes go through the service's rules.

**`PlanRepository.java`:** Spring Data reads the method **name** and writes the SQL. Each one includes the gym, so a plan is only ever found inside the caller's gym:

| Method | SQL it runs | Used for |
|---|---|---|
| `findByIdAndGymId(id, gymId)` | `SELECT … FROM plans WHERE id = ? AND gym_id = ?` | load one plan. Another gym's id simply finds nothing → 404 (tenancy) |
| `findAllByGymIdAndArchivedOrderByNameAsc(gymId, archived)` | `SELECT … FROM plans WHERE gym_id = ? AND archived = ? ORDER BY name` | the plans list (uses `ix_plans_gym`) |
| `existsByGymIdAndNameAndArchivedFalse(gymId, name)` | `SELECT TOP 1 1 FROM plans WHERE gym_id = ? AND name = ? AND archived = 0` | "is this name taken?" when creating |
| `existsByGymIdAndNameAndArchivedFalseAndIdNot(gymId, name, id)` | same `… AND id <> ?` | when editing: don't count the plan itself |

`name = ?` matches "Monthly" and "monthly" because the database collation (`…_CI_AS`, CI = case-insensitive) compares text that way. The check in Java gives a friendly message; the filtered unique index `ux_plans_gym_name` is the backstop if two requests race.

**`PlanDtos.java`:**
- `PlanRequest`: the JSON the web app sends. Its annotations are the first line of defence: name 2–40 characters, duration at least 1, a unit, price 0 to 100,000,000 paise. `Integer`/`Long` (not `int`/`long`) so a missing field is `null` and gets "enter a price" instead of silently becoming 0. The constructor trims the name.
- `PlanDto`: what goes back. `from(plan)` copies an entity into it, so entities never leave the service layer (ARCHITECTURE.md).

**`PlanService.java`:** the rules, step by step.
- `list(gymId, archived)`: active or archived plans, sorted by name.
- `create(gymId, req)`:
  1. `checkDuration`: the annotations can't know that the max depends on the unit, so the service checks: more than 365 days or 24 months → `400` under `durationCount`;
  2. name taken among active plans → `409 "you already have a plan with this name"` under `name`;
  3. `new Plan(gymId)` + `setDetails` + `save`.
- `update(gymId, planId, req)`: loads the plan **by id and gym** (404 otherwise), the same duration and name checks (skipping itself), then `setDetails`. There's no `save()` call: inside `@Transactional`, Hibernate notices the changed fields and writes an `UPDATE` when the method ends ("dirty checking"). Memberships aren't touched, because they hold their own copies (grill Q3).
- `archive` / `restore`: flip the flag. Restoring fails with `409` if an active plan now has the same name (the unique index would refuse it anyway).
- `forNewMembership(gymId, planId)`: used by members: the gym's own plan (else 404) that isn't archived (else `400` under `planId`).
- `@Transactional(readOnly = true)` on reads tells the database driver no writes will happen, which is slightly cheaper and documents intent.

**`PlanController.java`:** `/api/app/plans` (GET list, POST create, PUT `/{id}`, POST `/{id}/archive`, POST `/{id}/restore`). Every method starts with `gym(jwt)` = `requireOwner` + `requireGymId`, so the gym always comes from the signed token.

**Tests (`PlanFlowTest`):** create/list/edit/archive/restore, reusing an archived name then a clashing restore (`409`), "MONTHLY" vs "monthly" (`409`), another gym using the same name (fine), 25 months / 366 days / ₹10,00,001 refused, ₹0 allowed, an owner without a gym (`404`), and **gym B gets 404 for every action on gym A's plan**.

### `member/`: members and memberships
Same four layers as plans: `MemberController` → `MemberService` → `MemberRepository` / `MembershipRepository` → `Member` / `Membership`. Why members and memberships share one package: a membership never exists without its member, and every membership rule ("no overlaps", "only remove the latest") needs to look at the member's other memberships. Keeping them together means those rules live in one service.

**`Gender.java`**: an enum, `MALE / FEMALE / OTHER / UNSPECIFIED`, matching the database `CHECK`.

**`Member.java` (entity):** maps `members`. Like `Plan`, its only setters are `setDetails(...)` and `setArchived(...)`, used only by `MemberService`. `phone` and `emergencyPhone` are always stored as `+91…`.

**`Membership.java` (entity):** maps `memberships`. Two things make it special:
- **Every column is `updatable = false`.** A membership is a historical fact ("Asha was on monthly, 15 Jan – 14 Feb, ₹1,200"); once written it's never changed, only (if it was a mistake) deleted.
- **Its constructor does the copying and the maths:**
  ```java
  Membership(Member member, Plan plan, LocalDate startDate, UUID createdBy) {
      this.planName = plan.getName();                 // copies (grill Q3)
      this.durationCount = (short) plan.getDurationCount();
      this.durationUnit = plan.getDurationUnit();
      this.priceMinor = plan.getPriceMinor();
      this.startDate = startDate;
      this.endDate = MembershipDates.endDate(startDate, plan.getDurationCount(), plan.getDurationUnit());
      ...
  }
  ```
  So there's no way to create a membership with the wrong end date or without its snapshot.

**`MembershipRepository.java`** (method name → SQL):
| Method | SQL | Used for |
|---|---|---|
| `findAllByGymIdAndMemberIdOrderByEndDateDesc` | `SELECT … FROM memberships WHERE gym_id = ? AND member_id = ? ORDER BY end_date DESC` | the history on the member page |
| `findFirstByGymIdAndMemberIdOrderByEndDateDesc` | `SELECT TOP 1 … same …` | "the latest membership": overlap rule, default start, "only the latest can be removed" |
| `findByIdAndGymIdAndMemberId` | `… WHERE id = ? AND gym_id = ? AND member_id = ?` | the membership being removed must belong to this member **and** this gym |

All three are fast because of `ix_memberships_gym_member_end (gym_id, member_id, end_date DESC)`.

### `MemberRepository.java`: the status SQL (the heart of PRD-002)
Two simple methods first:
- `findByIdAndGymId(id, gymId)` → `SELECT … FROM members WHERE id = ? AND gym_id = ?` (load one member, tenancy-safe).
- `findByGymIdAndPhone(gymId, phone)` → `SELECT … FROM members WHERE gym_id = ? AND phone = ?` (duplicate check; uses `ux_members_gym_phone`).

Then the hand-written SQL. Spring can't derive "status" from a method name, so we write **native SQL** (real SQL Server SQL, run as-is) with `@Query(nativeQuery = true, …)`. The query is built from three reusable pieces, stored as Java text constants so every query shares the **same** status logic:

**Piece 1: `CURRENT`: every member + their latest membership + their status**
```sql
FROM members m
OUTER APPLY (
    SELECT TOP 1 ms.plan_name, ms.end_date
    FROM memberships ms
    WHERE ms.gym_id = m.gym_id AND ms.member_id = m.id
    ORDER BY ms.end_date DESC
) cur
CROSS APPLY (
    SELECT CASE
        WHEN cur.end_date IS NULL                    THEN 'NO_PLAN'
        WHEN :today > cur.end_date                   THEN 'EXPIRED'
        WHEN :today > DATEADD(day, -7, cur.end_date) THEN 'EXPIRING'
        ELSE 'ACTIVE'
    END AS status
) s
WHERE m.gym_id = :gymId
```
Line by line:
- `FROM members m`: start from the members table; `m` is a short nickname.
- `OUTER APPLY ( … ) cur`: "**for each member row**, run the query inside the brackets and attach its result as `cur`". The inner query is "this member's memberships, newest end date first, take only the first one" (`TOP 1 … ORDER BY end_date DESC`), i.e. the latest membership.
  - **OUTER** means: if the inner query finds nothing (a member with no plan), keep the member anyway, with `cur.plan_name` and `cur.end_date` as `NULL`. (`CROSS APPLY` would drop them, like an inner join.)
  - **Why not a plain `JOIN memberships`?** A join would give one row per membership (Asha 3 times if she renewed twice). `APPLY` with `TOP 1` gives exactly one row per member.
- `CROSS APPLY (SELECT CASE … END AS status) s`: a neat trick to give the computed status a name (`s.status`), so the filters below can say `s.status = 'ACTIVE'` instead of repeating the whole `CASE`. It always returns exactly one row, so `CROSS` is safe here.
- The `CASE` is checked top to bottom; the first true line wins:
  1. no latest membership → `NO_PLAN`;
  2. today is after the end date → `EXPIRED`;
  3. today is after (end − 7 days) → `EXPIRING`. `DATEADD(day, -7, cur.end_date)` = end date minus 7 days. With end = 14 Feb: end − 7 = 7 Feb, so 8–14 Feb are "expiring" (the last 7 days, including the end day);
  4. anything else → `ACTIVE`. A plan starting in the future also lands here (grill Q10).
- `:today` and `:gymId` are **parameters**: values passed in from Java, never pasted into the SQL text. That's what blocks SQL injection, and it's why "today" is decided in Java in India's time zone (`TimeConfig.gymToday`), not by SQL Server's `GETDATE()`, which would use the server's clock and time zone.
- `WHERE m.gym_id = :gymId`: tenancy: only the caller's gym.

**Piece 2: `FILTERS`: the list's optional filters**
```sql
  AND m.archived = :archived
  AND (:status = '' OR s.status = :status)
  AND (:name = '' OR m.name LIKE '%' + :name + '%'
       OR (:digits <> '' AND m.phone LIKE '%' + :digits + '%'))
```
- `(:status = '' OR s.status = :status)`: "if no status was chosen, let everyone through; otherwise only that status". One query handles every filter chip.
- **Why `''` and not `NULL` for "no filter":** when Java sends `NULL`, the SQL Server driver has to guess the parameter's type and can guess wrong ("varbinary"), which fails at run time. An empty string has an obvious type.
- `m.name LIKE '%' + :name + '%'`: "the name contains this text". `%` means "any characters". The collation is case-insensitive, so "ash" finds "Asha".
- `:digits` is the search text with everything but digits removed (done in Java). If the owner typed digits, the phone is searched too: "98765" finds `+919876543210`.
- **Escaping:** in `LIKE`, `%`, `_` and `[` are wildcards. `MemberService.escapeLike` wraps them in brackets (`%` → `[%]`), so searching "50%" looks for the text "50%" instead of "50 followed by anything".

**Piece 3: `SORT_AND_PAGE`**
```sql
ORDER BY
    CASE WHEN :sort = 'endDate' AND cur.end_date IS NULL THEN 1 ELSE 0 END,
    CASE WHEN :sort = 'endDate' THEN cur.end_date END,
    m.name, m.id
OFFSET :offset ROWS FETCH NEXT :size ROWS ONLY
```
- Sort by end date: the first `CASE` puts members with no plan (1) after everyone else (0); the second sorts by end date, soonest first. When sorting by name, both `CASE`s are constant, so they change nothing and `m.name` decides.
- `m.id` last makes the order fully stable, so "load more" never repeats or skips someone with the same name.
- `OFFSET … FETCH NEXT … ROWS ONLY`: SQL Server's paging: skip the first `offset` rows, return the next `size` (50). Page 0 → offset 0, page 1 → offset 50.

**The four queries built from the pieces**
| Method | SQL | Returns |
|---|---|---|
| `findPage(...)` | `SELECT m.id, m.name, m.phone, s.status, cur.plan_name AS planName, cur.end_date AS endDate` + CURRENT + FILTERS + SORT_AND_PAGE | one page of `MemberRowView` |
| `countPage(...)` | `SELECT COUNT(*)` + CURRENT + FILTERS | the total for "showing 50 of 132" / "load more" |
| `summary(gymId, today)` | `SELECT COUNT(CASE WHEN s.status = 'ACTIVE' THEN 1 END) AS active, …` + CURRENT + `AND m.archived = 0` | the dashboard numbers |
| `statusOf(gymId, id, today)` | `SELECT s.status` + CURRENT + `AND m.id = :id` | the status on the member page |

- `COUNT(CASE WHEN … THEN 1 END)`: `COUNT` counts non-NULL values; the `CASE` gives 1 for matching rows and NULL otherwise. So one pass over the members counts all four statuses at once. (`SUM` would return NULL for a gym with no members; `COUNT` returns 0.)
- **`MemberRowView` / `SummaryView`** are *projections*: Java interfaces whose getter names match the SQL column aliases (`planName`, `endDate`). Spring fills them in from each result row, so no entity is needed for a query that mixes two tables.
- **Why all four share `CURRENT` (build plan D2):** the dashboard says "12 expiring", the "expiring" chip lists exactly 12, and each of those members' pages says "expiring". Three separate implementations could drift; one piece of SQL can't disagree with itself.
- **Why not a view or a stored procedure (grill Q15):** a view can't take `:today`; a stored procedure would be one more database object to deploy, version and test for a single query. Native SQL in the repository is versioned with the code and tested with it.

### `MemberDtos.java`
- `MemberRequest`: name (required, ≤ 60), phone (required, `@IndianMobile`), optional gender, `dateOfBirth` (`@Past`), `emergencyPhone` (`@IndianMobile`), `notes` (≤ 500), and an optional `membership`. The constructor trims text and turns blank optional fields into `null`. On `PUT` the `membership` part is ignored: plans are started through their own endpoint.
- `MembershipRequest`: `planId` (required) and an optional `startDate` (empty = the default start).
- `MembershipDto`, `MemberDetail` (member + status + history newest first), `MemberRow` (one list line), `MemberPage` (`items`, `total`, `page`, `pageSize`), `MemberSummary` (four counts).

### `MemberService.java`: the rules, step by step
- `create(gymId, staffId, req)`:
  1. normalise the phone (`98765 43210` → `+919876543210`);
  2. `checkPhoneFree`: is the number already used in this gym? An archived member gets "this number belongs to an archived member; restore them instead", an active one "this number is already a member here" (`409` under `phone`, grill Q6);
  3. `apply`: date of birth not before 1920 (`400` "check the year"), emergency phone normalised, then `setDetails`;
  4. `save` the member (now it has an id);
  5. if a plan was chosen, `addMembership` (below);
  6. return `detail(member)`.
- `addMembership(member, staffId, req)` (private, shared by "add member" and "start a plan"):
  1. `planService.forNewMembership`: the gym's own, non-archived plan;
  2. `today` = India's date from the `Clock`;
  3. `latestEnd` = the member's latest membership's end date (or none);
  4. start = the chosen date, or `MembershipDates.defaultStart(today, latestEnd)`;
  5. `MembershipDates.startProblem` → `400` under `startDate` if it overlaps or is too far ahead;
  6. `save(new Membership(member, plan, start, staffId))`; the constructor copies the plan and computes the end date.
- `update(gymId, memberId, req)`: load (by id **and** gym, else `404`), phone check skipping this member, `apply`.
- `setArchived(gymId, memberId, true/false)`: archive or restore.
- `startPlan(gymId, staffId, memberId, req)`: refuses archived members (`409` "restore this member first"), then `addMembership`.
- `removeMembership(gymId, memberId, membershipId)`: the membership must belong to this member and gym (`404`), and must be the **latest** (`409` "only the latest plan can be removed" otherwise), so history never gets a hole in the middle.
- `list(gymId, q, status, sort, page)`:
  1. `status = "ARCHIVED"` becomes `archived = true` with no status filter; anything else must be one of the four statuses or blank (`400` "unknown status");
  2. `q` is trimmed, escaped for `LIKE`, and its digits pulled out;
  3. sort is `endDate` or `name`; page can't go below 0;
  4. run `findPage` and `countPage` with the same filters, wrap them in `MemberPage`.
- `summary(gymId)`: runs the summary SQL with today's date.
- `detail(member)` (private): `members.flush()` first. **Why:** Hibernate keeps new rows in memory until the transaction ends, but the native status query reads straight from the database; flushing writes the just-added membership so the status includes it. Then it loads the history and the status (from the same SQL as the list) and builds `MemberDetail`.

### `MemberController.java`
`/api/app/members`: `GET` (list: `q`, `status`, `sort`, `page`), `GET /summary`, `POST` (add), `GET /{id}`, `PUT /{id}`, `POST /{id}/archive`, `POST /{id}/restore`, `POST /{id}/memberships` (start a plan, `201`), `DELETE /{id}/memberships/{membershipId}` (`204`). Every method starts with `gym(jwt)` (owner + gym from the token). `GET /summary` sits next to `GET /{id}`; Spring prefers the exact word `summary` over the `{id}` placeholder.

### Tests (`MembershipDatesTest`, `PlanFlowTest`, `MemberFlowTest`)
`MemberFlowTest` runs against the real database:
- add with and without a plan (trimmed name and notes, phone normalised, end date matches `MembershipDates`);
- start dates: 31 days ahead refused, last year allowed (→ expired), 30 days ahead allowed (→ active);
- phone unique in the gym, the archived-member message, the same phone at another gym allowed;
- start a plan on a no-plan member (default start = today) and an expired one; an overlap refused; a plan price change applies only to the new membership; removing an older membership refused, the latest allowed; archived plans and archived members refused;
- edit details (date of birth before 1920 refused, emergency phone normalised);
- **status on the boundary days** with a pinned "today" T and 1-day plans (end = start): T+7 → active, T+6 → expiring, T → expiring, T−1 → expired, future start → active, none → no plan; summary 2/2/1/1; sort by end date with no plan last;
- search "ash", "98765", "50%" (literal), archived hidden except under "archived", an unknown status refused, and **each summary count equals the list total for that status**;
- **tenancy**: gym B gets `404` on every member endpoint for gym A's member, and can't use gym A's plan.


---

## PRD-003 backend: fees and payments

The idea in one line: **a membership is a bill; payments pay it off; the balance is always worked out, never saved.**
```
due     = price + joining fee − discount        (on the membership, fixed when it starts)
paid    = sum of its payments that aren't voided
balance = due − paid      →  PAID (0 left) / PARTLY_PAID / UNPAID
```
**Why never save the balance:** a saved balance has to be updated every time a payment is added or voided; one missed update and it's wrong forever. Computing it from the payments can't drift (ARCHITECTURE.md §5).

### `db/migration/V4__payments.sql`
- `ALTER TABLE memberships ADD joining_fee_minor …, discount_minor …`: adds two money columns to an existing table. `DEFAULT 0` fills them in for every existing membership, so old rows stay valid.
- `GO`: tells Flyway "run what's above first". SQL Server checks a whole batch before running it, so a constraint that mentions the new columns must be in a later batch than the `ALTER` that creates them.
- `ck_memberships_money`: no negative fee or discount, and the discount can't exceed price + fee (the bill can't go below ₹0).
- **`payments`** table:
  | Column | Why |
  |---|---|
  | `membership_id` | which bill this pays |
  | `member_id` | a copy of the membership's member, so the month list and "void → show member" need no extra join (decision Q23) |
  | `amount_minor` + `CHECK (> 0)` | paise; a ₹0 payment makes no sense |
  | `method` + `CHECK IN ('UPI','CASH')` | only these two (ARCHITECTURE.md §5) |
  | `paid_on DATE` | the day the money arrived, as a local date (so "December's collection" can't shift because of time zones) |
  | `recorded_by` → staff | who took the money |
  | `voided_at`, `voided_by`, `void_reason` | a wrong payment is **voided, never deleted**; `ck_payments_void` forces all three to be filled together or all empty |
- Indexes: `ix_payments_gym_membership (gym_id, membership_id)` for "this bill's payments"; `ix_payments_gym_paid_on (gym_id, paid_on)` for "this month's payments".

### `common/Money.java`
`rupees(paise)` → "₹1,200", "₹1,00,000", "₹350.50" for error messages ("that's more than what's left (₹500)").
- **Why hand-written grouping:** India groups the last 3 digits, then pairs (1,00,000 = one lakh). Java's `NumberFormat` can only group in equal sizes (it gave "100,000"), which the first test run caught. `indianGrouping` takes the last 3 digits, then walks the rest in 2s from the left.
- Paise are split off with `% 100` on whole numbers: no decimals, no rounding errors.

### `payment/`: the package
- **`PaymentMethod`**: enum `UPI`, `CASH`.
- **`Payment`** (entity): every field `updatable = false` except the three void columns. `markVoided(staffId, reason, now)` is the only change ever made to a payment.
- **`PaymentRules`** (pure functions, unit-tested):
  - `check(amount, paidOn, balance, today)`: nothing left → "nothing is left to pay on this plan"; amount > balance → "that's more than what's left (₹…)" (no advance credit, Q4); date after today → "the payment date can't be in the future" (Q8).
  - `checkAdjustments(price, fee, discount)`: discount > price + fee → 400.
  - **Why separate from the service:** the same rules run in two places (recording a payment, and paying while starting a plan); one copy means they can't differ.
- **`PaymentRepository`**: the queries (below).
- **`PaymentService`**:
  - `record(gymId, staffId, memberId, membershipId, req)`: ① `memberService.membershipOf(...)`: the membership must belong to this member **and** this gym (404 otherwise); ② date defaults to today in India; ③ balance = `due − paidFor(...)`; ④ `PaymentRules.check`; ⑤ save; ⑥ return the refreshed member page.
  - `voidPayment(gymId, staffId, paymentId, reason)`: find by id **and gym** (404), refuse a second void (409), `markVoided`. No `save()` call is needed: Hibernate writes the change at the end of the `@Transactional` method (dirty checking, explained in PRD-002).
  - `dues(gymId, page)`, `summary(gymId, month)`, `monthPayments(gymId, month)`: run the SQL below and wrap it in DTOs. `parseMonth("2026-12")` uses Java's `YearMonth`; blank = this month in India; anything else → 400 "use a month like 2026-12".
- **`PaymentController`**: `POST /api/app/members/{memberId}/memberships/{membershipId}/payments`, `POST /api/app/payments/{paymentId}/void`, `GET /api/app/fees/dues`, `/fees/summary?month=`, `/fees/payments?month=`. Owner only; gym from the token.
- **`PaymentDtos`**: `PaymentRequest` (amount ≥ 100 paise, method, optional date and note), `VoidRequest` (reason required), `PaymentDto`, `DueRow`, `DuePage`, `FeeSummary`, `PaymentRow`.

**Why does `PaymentService` call `MemberService`, not the other way round?** Recording a payment needs a membership and returns a member page, so it depends on members. `MemberService` uses only `PaymentRepository` and `PaymentRules` (not `PaymentService`), so there's no loop where two services need each other.

### The queries in `PaymentRepository`, line by line
**Derived from method names:**
| Method | SQL |
|---|---|
| `findByIdAndGymId` | `SELECT … FROM payments WHERE id = ? AND gym_id = ?` |
| `findAllByGymIdAndMembershipIdInOrderByPaidOnDescCreatedAtDesc(gymId, ids)` | `… WHERE gym_id = ? AND membership_id IN (?, ?, …) ORDER BY paid_on DESC, created_at DESC`: **one** query for all of a member's bills, instead of one query per bill (the "N+1" problem) |
| `existsByGymIdAndMembershipId` | `SELECT TOP 1 1 … WHERE gym_id = ? AND membership_id = ?`: does this bill have any payment at all (voided included)? |

**`paidFor`: JPQL** (a query language over Java entities, not tables):
```sql
select coalesce(sum(p.amountMinor), 0) from Payment p
where p.gymId = :gymId and p.membershipId = :membershipId and p.voidedAt is null
```
`SUM` of no rows is `NULL`; `COALESCE(x, 0)` means "x, or 0 if x is NULL". `voidedAt is null` leaves voided payments out.

**`DUES`: the shared piece for "who owes money"**
```sql
FROM memberships ms
JOIN members m ON m.id = ms.member_id AND m.gym_id = ms.gym_id
CROSS APPLY (
    SELECT COALESCE(SUM(p.amount_minor), 0) AS amount
    FROM payments p
    WHERE p.gym_id = ms.gym_id AND p.membership_id = ms.id AND p.voided_at IS NULL
) paid
WHERE ms.gym_id = :gymId
  AND m.archived = 0
  AND ms.price_minor + ms.joining_fee_minor - ms.discount_minor > paid.amount
```
- `JOIN members`: we need the member's name and phone, and to skip archived members.
- `CROSS APPLY (SELECT SUM …) paid`: for **each** membership, add up its non-voided payments. An aggregate with no `GROUP BY` always returns exactly one row (0 when there are no payments), so `CROSS APPLY` never drops a membership. It's the same "run this for each row" idea as PRD-002's `OUTER APPLY`.
- The last line keeps only bills where due > paid. A ₹0 plan has due 0, so it can never appear (Q12).
- It's used three ways: `dues(...)` adds `SELECT` columns + `ORDER BY ms.start_date` (oldest debt first, Q16) + `OFFSET/FETCH` paging; `dueTotals(...)` uses `COUNT(*)` and `SUM(due − paid)` for the dashboard's "₹… due"; the fees screen's count comes from the same place, so the list and the number always agree.

**`monthTotals`: one month's collection, split by method**
```sql
SELECT COALESCE(SUM(p.amount_minor), 0) AS totalMinor,
       COALESCE(SUM(CASE WHEN p.method = 'UPI'  THEN p.amount_minor END), 0) AS upiMinor,
       COALESCE(SUM(CASE WHEN p.method = 'CASH' THEN p.amount_minor END), 0) AS cashMinor
FROM payments p
WHERE p.gym_id = :gymId AND p.voided_at IS NULL AND p.paid_on >= :from AND p.paid_on < :to
```
- `SUM(CASE WHEN method = 'UPI' THEN amount END)`: the `CASE` gives the amount for UPI rows and `NULL` for others; `SUM` ignores `NULL`s. So one pass gives three totals.
- `paid_on >= :from AND paid_on < :to` with `from` = 1 Dec and `to` = 1 Jan: a **half-open range**. It includes every day of December (31st too) and nothing from January, and it works for any month length without knowing whether it has 28, 30 or 31 days. It also uses `ix_payments_gym_paid_on`.

**`monthPayments`: the list on the "collected" tab**: payments joined to members (name) and memberships (plan name) for the month, newest first. `CAST(CASE WHEN voided_at IS NULL THEN 0 ELSE 1 END AS BIT) AS voided` turns "is there a void date?" into true/false for the screen, which shows voided payments struck through.

### Changes to `member/`
- **`Membership`**: + `joiningFeeMinor`, `discountMinor` (set once in the constructor) and `dueMinor()` = price + fee − discount.
- **`MemberDtos.MembershipRequest`**: + `joiningFeeMinor`, `discountMinor` (0 to ₹10,00,000) and an optional `payment` (`@Valid` checks it too). A second constructor `(planId, startDate)` keeps old callers simple.
- **`MemberDtos.MembershipDto.from(membership, payments)`**: works out `paidMinor` (skipping voided), `dueMinor`, `balanceMinor` and `paymentStatus` (`paid >= due` → PAID; `paid > 0` → PARTLY_PAID; else UNPAID). Doing it here means the page always shows numbers computed from the very payments it lists.
- **`MemberService.addMembership`**: after the date checks → `PaymentRules.checkAdjustments` → save the membership with fee and discount → if a `payment` came with it, `PaymentRules.check` against the new bill's due and save it. **Both happen in one transaction:** if the payment is refused, the exception rolls back the membership too, so you never get "plan started but payment lost" (tested).
- **`MemberService.removeMembership`**: + `if (payments.existsByGymIdAndMembershipId(...)) → 409 "this plan has payments, so it can't be removed"`. Even voided payments block it, because they're kept as history (decision Q11, revised while building).
- **`MemberService.membershipOf(gymId, memberId, membershipId)`**: new public helper for `PaymentService`: checks the member is in the gym, then the membership belongs to that member.
- **`MemberService.detail`**: loads all payments of all the member's memberships in **one** query (`…MembershipIdIn…`), groups them in Java by membership (`Collectors.groupingBy`), and builds each `MembershipDto` with its own payments.

### Tests
- `PaymentRulesTest` (unit): up to the balance OK; over the balance, future dates and fully paid bills refused with the exact messages; discount limit; `Money.rupees` for ₹1,200 / ₹1,00,000 / ₹350.50 / ₹0 / ₹99,99,999 / ₹1,23,45,678.01.
- `PaymentFlowTest` (real database): fee ₹500 + discount ₹200 on ₹1,200 → due ₹1,500, then ₹1,000 cash → PARTLY_PAID, ₹500.01 refused, ₹500 UPI → PAID; discount too big refused; pay while joining; **a refused payment rolls back the new plan**; void needs a reason, can't happen twice, puts the balance back; removal blocked with payments (even voided) and allowed without; dues exclude paid, ₹0 and archived; month totals split UPI/cash, voided excluded, a payment on the last day of last month counts in last month; bad month → 400; **gym B gets 404 / zeros for everything of gym A**.
- `TestAccounts.cleanUp` now deletes `payments` first (they point at memberships and staff).

---

## PRD-004 backend: member sign-in with a one-time code

### How it works
```
member types phone ──▶ POST /api/auth/member/otp
                          ├─ limits: 30 s since the last code? 5 codes this hour?   (else 429)
                          ├─ make 6 random digits, store only HMAC(phone:code), valid 5 minutes
                          └─ SMS the code ONLY if the number belongs to a member   (same answer either way)
member types code   ──▶ POST /api/auth/member/verify
                          ├─ newest usable code for this phone? (not used, not expired, < 5 wrong tries)
                          ├─ wrong → +1 failed try, 401
                          ├─ right → which gyms is this phone a member at?
                          │     0 → 401 "isn't registered"     2+ → { choices } (code kept)
                          └─ 1 (or the chosen one) → code used up → access token + refresh cookie
```
After that, members stay signed in exactly like owners (two tokens, PRD-001): a 15-minute access token with `scope = "member"`, and a 30-day refresh token in its own cookie `spotr_mrt` (path `/api/auth/member`), rotated on every use.

### `db/migration/V5__member_auth.sql`
- **`member_otps`**: `phone`, `code_hash CHAR(64)`, `expires_at`, `attempts`, `consumed_at`, `created_at`. Index `(phone, created_at DESC)` serves both "this number's newest code" and "how many codes in the last hour".
  - **No `gym_id`** (decision Q10): a code belongs to a phone number before we know any gym. It's the one table without one, and that's why.
- **`member_refresh_tokens`**: like `staff_refresh_tokens` but pointing at `members` (`ON DELETE CASCADE`: if a member row is ever deleted, their sessions go with it).

### Why an HMAC and not a plain hash (decision Q5)
A 6-digit code has only 1,000,000 possibilities. If someone copied `member_otps` and codes were stored as plain SHA-256, they could hash all million numbers in under a second and read every code. An **HMAC** is a hash mixed with a secret key (we reuse the server's `JWT_SECRET` key): without the key, the stored values are useless. `hmac(phone, code)` = HMAC-SHA256 of `"+919876543210:123456"`. Including the phone means the same code for two numbers gives different values.

Comparing uses `MessageDigest.isEqual(...)`, which takes the same time whether the first or last character differs, so an attacker can't learn a hash byte by byte from timing.

### `memberauth/` files
- **`MemberOtp`** (entity): `usable(now)` = not used, not expired, fewer than 5 wrong tries; `failedAttempt()`; `consume(now)`. `created_at` is set from the app's `Clock`, not by the database, so the "30 seconds" and "1 hour" rules use the same clock as everything else.
- **`MemberOtpRepository`**:
  | Method | SQL |
  |---|---|
  | `findFirstByPhoneOrderByCreatedAtDesc` | `SELECT TOP 1 … FROM member_otps WHERE phone = ? ORDER BY created_at DESC` |
  | `countByPhoneAndCreatedAtAfter` | `SELECT COUNT(*) FROM member_otps WHERE phone = ? AND created_at > ?` |

  **Why limits are stored in the database:** rate limiting needs memory shared by every request. Redis was dropped (no Docker), and the OTP table already has a row per request, so counting rows is the limit (Q4).
- **`MemberRefreshToken`** + **`MemberRefreshTokenRepository`**: the member versions of the staff refresh-token table, including the one-statement `revokeIfActive` (explained in PRD-001: check and use up in one `UPDATE`, so a token can't be used twice).
- **`SmsSender`** (interface) and **`DevSmsSender`**: an interface means "anything that can `send(phone, message)`". The dev version writes `[dev sms] to +91*****43210: 482913 is your spotr code…` to the API log (`log.warn` so it stands out). A real provider later is one new class; nothing else changes. **In tests**, a `CapturingSms` marked `@Primary` replaces it and remembers the last code per number.
- **`MemberAuthService`**:
  - `requestCode(phone)`: ① normalise; ② newest code less than 30 s old → `429 "wait N seconds…"`; ③ 5 codes in the last hour → `429`; ④ random 6 digits from `SecureRandom` (`"%06d"` keeps leading zeros, e.g. `004213`); ⑤ save the HMAC with a 5-minute expiry; ⑥ SMS only if `memberService.signInChoices(phone)` isn't empty. Steps ②–⑤ happen for **every** number, so a stranger can't tell members from non-members by the answer or the limits (Q3).
  - `verify(phone, code, memberId)`: ① newest usable code, else 401; ② HMAC compare; wrong → `failedAttempt()` + 401; ③ `signInChoices(phone)`: none → 401 "isn't registered"; one → that one; several → the one matching `memberId`, or return `GymChoices` **without** using up the code; ④ `consume` + `issue`.
    - **`@Transactional(noRollbackFor = ApiException.class)`**: normally, when a method throws, Spring undoes all its database changes. A wrong code throws a 401, but the "+1 failed try" **must** stay saved, otherwise the 5-try limit would never be reached. `noRollbackFor` tells Spring "keep the changes even when this exception is thrown". A test proves 5 wrong tries burn the code.
  - `refresh(raw)`: rotate the cookie (same as staff), then `memberService.activeMember(id)`. An archived member gets 401, so archiving signs a member out within 15 minutes.
  - `logout(raw)`: revoke this device's token.
  - `issue(...)`: new raw token via `RefreshTokenService.newRawToken()` (shared with staff, Q7), its SHA-256 saved, access token via `jwtService.issueMember(memberId, gymId)`.
- **`MemberAuthController`**: `POST /api/auth/member/otp` (`202 Accepted` = "we've taken your request"), `/verify` (200 with a session + cookie, or 200 with `choices`), `/refresh`, `/logout`. The cookie flags are the same as the staff one, with a different name and path so both sessions can live in one browser.
- **`MemberAuthDtos`**: `CodeRequest`, `VerifyRequest` (code must be exactly 6 digits: `@Pattern("\\d{6}")`), `CodeSent`, `MemberSession`, `GymChoices`.

### Changes elsewhere
- **`auth/RefreshTokenService`**: `newRawToken()` and `hash()` are now public statics, shared with member tokens.
- **`auth/JwtService`**: `issueMember(memberId, gymId)` (claims `sub`, `scope = "member"`, `gymId`) and `memberId(jwt)`.
- **`config/SecurityConfig`**: `/api/me` and `/api/me/**` need `SCOPE_member`. Since `/api/app/**` needs `SCOPE_staff`, a member token gets **403** on owner screens and an owner token gets 403 on member pages (tested both ways).
- **`common/PhoneNumbers.mask`**: `+919876543210` → `+91*****43210` for logs (ARCHITECTURE.md: never log full numbers).
- **`member/MemberRepository.findAllByPhoneAndArchivedFalse(phone)`**: `SELECT … FROM members WHERE phone = ? AND archived = 0`, **across all gyms**. It's the one deliberate cross-gym query (Q10), used only at sign-in, after the caller proved they hold the phone, and it returns only gym names to them.
- **`member/MemberService`**: `signInChoices(phone)` (member id, gym id, gym name, member name per gym), `activeMember(id)`, and `home(gymId, memberId)`, which reuses `detail(...)` (status SQL + money + payments) and adds:
  - **renewal amount** (Q8): only when the latest plan is fully paid and EXPIRING/EXPIRED → `planService.currentPrice(...)` (today's price if the plan is still offered) or else the old price;
  - **payment history** (Q12): non-voided payments of all memberships, sorted newest first in Java, first 20.
- **`plan/PlanService.currentPrice(gymId, planId)`**: `Optional` of the price if the plan isn't archived.
- **`member/MemberHomeController`**: `GET /api/me` → `memberService.home(gym from token, member from token)`. There's no id in the URL at all, so a member can only ever see themselves.

### Tests (`MemberAuthFlowTest`, real database)
Code sent and stored only as a 64-char HMAC; spaced number accepted; signed in with the cookie; `/api/me` shows their gym, ACTIVE status and ₹1,200 left; member token 403 on `/api/app/me` and owner token 403 on `/api/me`; a used code fails; refresh rotation and logout; unknown number → same 202 and no SMS; second request within 30 s → 429; 6th in an hour → 429 (the test "ages" rows with SQL instead of waiting); 5 wrong tries burn even the right code; an expired code fails; one number at two gyms → choices, then choosing Gym B works with the same code; archived member → refresh 401; renewal = the raised price ₹1,400 after the plan expired, and history shows the ₹1,200 payment.

---

## PRD-005 backend: check-ins

### How it works
```
poster QR = https://<site>/me/checkin?c=k3x9q2m7ab        (k3x9… = the gym's secret check-in code)
member scans ──▶ POST /api/me/checkins { code }   (member token)
                  ├─ code belongs to THIS member's gym?          else 400 "this QR is for a different gym"
                  ├─ latest plan started and not ended today?     else 409 with the reason
                  └─ already a check-in today?  yes → 200 "already" ; no → save → 201
desk ──▶ POST /api/app/members/{id}/checkins  (any non-archived member; the desk decides)
     ──▶ DELETE /api/app/members/{id}/checkins/today   (mistakes, today only)
```

### `db/migration/V6__check_ins.sql`
- **Adding a required column to a table that already has rows** takes three steps:
  1. `ALTER TABLE gyms ADD checkin_code NVARCHAR(16) NULL`: add it empty (a `NOT NULL` column can't be added to existing rows without a value);
  2. `UPDATE gyms SET checkin_code = LOWER(LEFT(REPLACE(CONVERT(NVARCHAR(36), NEWID()), '-', ''), 10))`: give every existing gym its own random code. `NEWID()` makes a new random GUID **per row**; turning it into text, removing the dashes and taking the first 10 characters gives a hard-to-guess code;
  3. `ALTER COLUMN … NOT NULL` + a **unique index**, so from now on every gym must have one and no two can share one.

  The `GO` lines split these into separate batches, so SQL Server sees the new column before the `UPDATE` uses it.
- **`check_ins`**: `checked_in_on DATE` (the gym's local day) + `checked_in_at DATETIMEOFFSET` (the exact moment) + `source` (`MEMBER` / `STAFF`) + `recorded_by` (only for desk check-ins).
  - `ux_check_ins_member_day (member_id, checked_in_on)`: **unique**, so the database itself refuses a second check-in for the same member on the same day, even if two scans arrive in the same millisecond (Q2).
  - `ix_check_ins_gym_day (gym_id, checked_in_on)`: "today's check-ins at this gym" and monthly counts.

### Gym check-in code (`gym/`)
- `Gym.checkinCode`, set at setup by `GymService.newCheckinCode()`: 10 characters from `a-z0-9` picked with `SecureRandom`. That's 36¹⁰ ≈ 3.6 million billion possibilities, so nobody can guess another gym's poster.
- `GymService.regenerateCheckinCode(gymId)` (behind `POST /api/app/gym/checkin-code`): a new code, so every old poster stops working.
- `GymService.gymIdForCheckinCode(code)` → `GymRepository.findByCheckinCode` → `SELECT … FROM gyms WHERE checkin_code = ?` (uses the unique index).
- The code is **not** in `GymDto`, which members receive on their page; a member only ever gets it by scanning the poster in the gym (Q5).

### `attendance/` files
- **`CheckInSource`**: enum `MEMBER`, `STAFF`.
- **`CheckIn`** (entity): every column `updatable = false`. A check-in is never edited, only deleted (today's, by the desk).
- **`CheckInRepository`** (public, because `MemberService` reads visit counts):
  | Method | SQL | Used for |
  |---|---|---|
  | `findByGymIdAndMemberIdAndCheckedInOn` | `… WHERE gym_id = ? AND member_id = ? AND checked_in_on = ?` | "already checked in today?", undo |
  | `countByGymIdAndMemberIdAndCheckedInOnBetween` | `SELECT COUNT(*) … AND checked_in_on BETWEEN ? AND ?` | visits this month (1st of the month → today) |
  | `findFirstByGymIdAndMemberIdOrderByCheckedInOnDesc` | `SELECT TOP 1 … ORDER BY checked_in_on DESC` | last visit |
  | `forDay(gymId, day)` (JPQL) | see below | today's list |
- **`forDay`: why JPQL here and not native SQL.** The first version was native SQL, and the test failed with *"Cannot project microsoft.sql.DateTimeOffset to java.time.Instant"*. A native query returns whatever the database driver gives, and for `DATETIMEOFFSET` columns the SQL Server driver gives its own `DateTimeOffset` class, which Spring doesn't know how to convert. JPQL queries the **entities**, and Hibernate converts columns to the entity's Java types (`Instant`). So:
  ```sql
  select ci.memberId as memberId, m.name as name, ci.checkedInAt as checkedInAt, ci.source as source
  from CheckIn ci, com.spotr.member.Member m
  where m.id = ci.memberId and m.gymId = ci.gymId and ci.gymId = :gymId and ci.checkedInOn = :day
  order by ci.checkedInAt desc
  ```
  `from CheckIn ci, Member m where m.id = ci.memberId` joins two entities that have no Java link between them, just by matching ids (a "theta join"). Hibernate turns it into an ordinary SQL join. **Rule of thumb learned:** use native SQL when you need SQL Server features (APPLY, OFFSET/FETCH, CASE tricks); use JPQL when you need exact Java types back (Q14).
- **`AttendanceService`**:
  - `memberCheckIn(gymId, memberId, code)`: ① the code's gym (lowercased, trimmed) must equal the gym in the member's token; ② the member must not be archived; ③ the latest membership must exist, have started (`today >= start`) and not ended (`today <= end`), else a 409 saying which; ④ `checkInToday(...)`.
  - `staffCheckIn(gymId, staffId, memberId)`: any non-archived member; returns the refreshed member page.
  - `undoToday(gymId, memberId)`: today's row or 404; delete.
  - `today(gymId)`: `forDay(today)` + count.
  - `inactive(gymId, days)`: only 7, 14 or 30 (else 400), delegated to `MemberService.inactive`.
  - `checkInToday(...)` (private): if today's row exists, reuse it (`alreadyCheckedIn = true`); else save a new one; then count visits this month.
- **`AttendanceController`**: `POST /api/me/checkins` (member token; **201** on the first check-in, **200** when already done, so the screen can say which), `POST /api/app/members/{id}/checkins`, `DELETE /api/app/members/{id}/checkins/today`, `GET /api/app/checkins/today`, `/inactive?days=`, `/code`.
- **`AttendanceDtos`**: `CheckInRequest`, `CheckInResult`, `TodayRow`, `Today`, `Code`.
- **`common/Dates.shortDate`**: "14 feb" for messages like "your plan ended on 14 feb".

### The "inactive members" SQL (`MemberRepository.inactive`)
PRD-002's status SQL was one constant `CURRENT` ending in `WHERE m.gym_id = :gymId`. To add another `APPLY` it had to go **before** the `WHERE`, so `CURRENT` was split: `CURRENT_FROM` (FROM + the two APPLYs) and `CURRENT = CURRENT_FROM + "WHERE m.gym_id = :gymId"`. Every existing query still uses `CURRENT` unchanged.
```sql
SELECT m.id, m.name, m.phone, s.status, lv.last_visit AS lastVisit
FROM members m
OUTER APPLY ( …latest membership… ) cur
CROSS APPLY ( …CASE → status… ) s
OUTER APPLY (
    SELECT MAX(ci.checked_in_on) AS last_visit
    FROM check_ins ci
    WHERE ci.gym_id = m.gym_id AND ci.member_id = m.id
) lv
WHERE m.gym_id = :gymId
  AND m.archived = 0
  AND s.status IN ('ACTIVE', 'EXPIRING')
  AND (lv.last_visit IS NULL OR lv.last_visit < :since)
ORDER BY lv.last_visit, m.name, m.id
```
- `MAX(checked_in_on)` = the last visit (NULL if never).
- `status IN ('ACTIVE','EXPIRING')`: only people still on a running plan (Q6), using **the same status definition as every other screen**.
- `lv.last_visit IS NULL OR lv.last_visit < :since` with `:since = today − 7` (or 14, 30): never came, or not since then.
- `ORDER BY lv.last_visit`: in SQL Server, NULLs sort **first** in ascending order, so "never came" appears at the top, then the longest-absent.

### Changes in `member/`
- `MemberDetail` and `MemberHome` gain `lastVisit`, `visitsThisMonth`, `checkedInToday` (computed in `detail(...)` from `CheckInRepository`: count from the 1st of this month to today, in the gym's timezone).
- `MemberService.member(...)`, `latestMembership(...)`, `inactive(...)`: small public helpers for the attendance service, so the member rules stay in one place.

### Tests (`AttendanceFlowTest`)
Member tokens are made directly with `JwtService.issueMember`, because sign-in itself is already tested in PRD-004. Covered:
- the first scan → 201, a second scan (even with the code in capitals) → 200 "already", visits = 1, the member page shows "checked in today", the today list shows the name and `MEMBER`;
- another gym's code → 400; no plan / not started / ended → 409 with the exact wording;
- desk check-in works for an expired member, a repeat keeps one row, undo works once then 404, an archived member → 409;
- a new code → the old code fails and the new one works;
- inactive: never-came first, then the 10-day absentee, with expired and no-plan members excluded; 14 days narrows the list; 5 days → 400;
- **gym B sees zero and gets 404s for gym A's check-ins.**

---

## PRD-006 backend: trainers and PT packages

### Who can do what (decision Q6)
Every `/api/app/**` request already needs a staff token (`SCOPE_staff`). Inside, each controller method now picks one of two checks:
- **any staff of the gym** → `JwtService.requireGymId(jwt)`: member list/summary/detail, plans list, desk check-in/undo, today's check-ins, PT session log/delete (+ own-client check), `/pt/mine`, `/trainers/me`;
- **owner only** → `JwtService.requireOwner(jwt)` + `requireGymId(jwt)`: everything that changes members, plans, money, settings, trainers, and selling PT.

Keeping the decision in each controller method (rather than a central URL list) means you can read a method and see exactly who may call it.

**One thing learned while testing:** Spring checks the request body (`@Valid`) **before** the method body runs. So a trainer sending an *invalid* body to an owner-only endpoint gets `400` (validation) instead of `403`; with a valid body they get `403`. Nothing is changed either way. It's noted as a known limit.

### `db/migration/V7__trainers_pt.sql`
- `staff`: the role check is dropped and re-created to allow `TRAINER`; `active BIT DEFAULT 1` (Q4); `shifts NVARCHAR(MAX)` JSON with `ISJSON` (Q5).
- `trainer_invites`: one row per invite link; `token_hash` (SHA-256, unique), `expires_at` (7 days), `accepted_at` (single use).
- `pt_packages` (`sessions_total` 1–200, `price_minor`, `start_date`, `trainer_id → staff`) and `pt_sessions` (`session_on`, `logged_by`).
- **`payments` now pays for a membership *or* a PT package (Q11):**
  1. `membership_id` must become nullable. SQL Server refuses to change a column that an index or foreign key uses, so the script **drops** `ix_payments_gym_membership` and `fk_payments_membership`, changes the column, and **re-creates** them;
  2. adds `pt_package_id → pt_packages`;
  3. `ck_payments_target`: `(membership_id IS NOT NULL AND pt_package_id IS NULL) OR (membership_id IS NULL AND pt_package_id IS NOT NULL)` means **exactly one** of the two, so every payment is attached to exactly one thing.

### Staff changes
- `Staff.Role` gains `TRAINER`; `Staff.trainer(...)` creates one already in the inviting gym; `setActive`, `setShifts`.
- `StaffAuthService.signin` and `refresh` call `requireActive(staff)` → `401 "your account is turned off. ask the gym owner."`. A turned-off trainer can't get new tokens, so their last 15-minute access token runs out and they're out.
- `StaffAuthService.startSession(staff)`: the same "make access + refresh tokens" step used by sign-up, now also used after accepting an invite.
- `StaffRepository`: `findByIdAndGymId`, `findAllByGymIdAndRoleOrderByNameAsc` (`SELECT … FROM staff WHERE gym_id = ? AND role = ? ORDER BY name`).

### `trainer/`
- **`TrainerInvite`** (entity): `usable(now)` = not accepted and not expired; `accept(now)`.
- **`TrainerInviteRepository`**: `findByTokenHash` (unique index); `findAllByGymIdAndAcceptedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc` = "pending invites" (`… WHERE gym_id = ? AND accepted_at IS NULL AND expires_at > ? ORDER BY created_at DESC`).
- **`TrainerService`**:
  - `invite(gymId, ownerId, name, phone)`: normalise the phone; if any staff already has it → 409; make a token with `RefreshTokenService.newRawToken()` (32 random bytes), save only its hash, and return the raw token **once**, for the link. The same "store only a hash" idea as refresh tokens: whoever copies the database can't use pending links.
  - `inviteInfo(token)`: hash the token, find a usable invite → gym name, name, phone (for the join page), else `404 "this invite link has expired or was already used"`.
  - `accept(token, email, password)`: usable invite; password ≤ 72 bytes; email and phone not already staff; `invite.accept(now)`; save `Staff.trainer(...)` with a BCrypt hash. The controller then calls `startSession`, so the trainer is signed in straight away.
  - `list`, `setActive`, `setShifts` (reuses `OpeningHours.problem()` and `tidy()`, the same rules as gym timings), `trainer(gymId, id)` (only `TRAINER`s of this gym, so the owner can't be turned off: there'd be nobody left to turn them back on), `me`.
- **`TrainerController`**: owner endpoints under `/api/app/trainers…`, the trainer's own `/api/app/trainers/me`, and the public `GET /api/public/invites/{token}`. `SecurityConfig` now lets `/api/public/**` through without a token (also for PRD-007).
- **`StaffAuthController.acceptInvite`**: `POST /api/auth/staff/accept-invite` → `201` + refresh cookie, same as sign-up.

### `pt/`
- **`PtPackage`**, **`PtSession`** (entities, never edited).
- **`PtPackageRepository`**, **`PtSessionRepository`** (method-name queries: by id+gym, by member, by trainer, count by package, sessions for several packages at once).
  - **Lesson:** these were first written as two interfaces nested inside one `PtRepositories` class, and the app wouldn't start ("No qualifying bean of type PtPackageRepository"). **Spring Data only scans top-level repository interfaces** unless told otherwise, so they're now separate files.
- **`PtReader`** (read-only, made only of repositories): builds a member's packages for the member page (sessions loaded in **one** query for all packages, grouped in Java, plus the trainer's name).
  - **Why it exists:** `MemberService` needs PT packages for the member page, and `PtService` needs `MemberService` (to check the member and return the page). If each service needed the other, Spring couldn't create either. A small reader that depends on neither breaks the loop.
- **`PtService`**:
  - `sell(gymId, ownerId, memberId, req)`: member exists and isn't archived; trainer is this gym's and is turned on; start date today or earlier (the payment is dated on it, and payments can't be in the future); save the package; if the price > 0, save `Payment.forPtPackage(...)` for the **full price** (paid upfront, Q8).
  - `logSession(gymId, staffId, owner?, packageId)`: package by id+gym (404); a trainer may only log their own client (403 "this is another trainer's client"); `count < sessions_total` else 409 "no sessions left"; save today's session.
  - `deleteSession(...)`: same ownership check; only a session dated today (409 otherwise).
  - `mine(gymId, trainerId)`: the trainer's packages with member names and sessions used.
- **`PtController`**: `POST /api/app/members/{id}/pt-packages` (owner), `POST /api/app/pt-packages/{id}/sessions`, `DELETE /api/app/pt-sessions/{id}`, `GET /api/app/pt/mine`.

### Money changes
- `Payment.forPtPackage(...)`: a payment with `ptPackageId` set and `membershipId` null.
- `PaymentRepository.monthPayments` now uses **`LEFT JOIN`** to memberships and to PT packages (+ their trainer):
  ```sql
  COALESCE(ms.plan_name, N'PT · ' + st.name) AS planName
  …
  LEFT JOIN memberships ms ON ms.id = p.membership_id AND ms.gym_id = p.gym_id
  LEFT JOIN pt_packages pp ON pp.id = p.pt_package_id AND pp.gym_id = p.gym_id
  LEFT JOIN staff st ON st.id = pp.trainer_id
  ```
  A plain `JOIN memberships` would **drop** PT payments, since they have no membership. `LEFT JOIN` keeps every payment and fills in NULLs where there's no match; `COALESCE` picks the plan name, or "PT · Ravi" when it's a PT payment.
- `monthTotals` needed no change: it only reads `payments`, so PT money is in the month's collection automatically (Q11). The dues SQL is joined from `memberships`, so PT never shows as due (it's paid upfront).
- `MemberDetail.ptPackages` (from `PtReader`).

### Tests (`TrainerFlowTest`)
- **Invites:** the public info shows the gym and name; accepting gives a `TRAINER`; a second accept → 404; the phone becomes taken (409); an expired link → 404.
- **Trainer permissions:** reads members, plans, check-ins and can check in; gets **403** on creating members, plans, fees, dues, trainers, the check-in code, archiving, and gym settings.
- **Turning off and on:** off → sign-in 401 with the message; on → works; shifts are saved, read by the trainer, and validated; the owner can't be turned off (404).
- **PT:** a ₹6,000 cash sale shows in this month's cash and as "PT · Ravi"; dues still count only the unpaid membership; trainers can't sell (403); Meera can't log Ravi's client (403); Ravi logs up to the limit, then 409; "my clients" shows sessions used; today's session can be deleted, yesterday's can't (409); a turned-off trainer can't get new clients.
- **Tenancy:** gym B sees no trainers, can't turn off or log for gym A, can't sell gym A's trainer, and gym A's trainer can't read gym B's member.

---

## PRD-007 backend: public gym page and trial requests

### The idea
`/api/public/**` needs no token (`SecurityConfig`, since PRD-006), so anyone can read a gym's page and send a free-trial request. The owner reads and updates those requests ("leads") under `/api/app/leads`, owner only.

### `db/migration/V8__leads.sql`
One table, `leads`: `gym_id`, `name`, `phone` (E.164), `preferred_date` (the gym's local date), `note` (optional), `status` (CHECK: NEW, CONTACTED, JOINED, LOST; default NEW), `created_at`, `updated_at`.

Two indexes, each written for one exact query:
- `ix_leads_gym_created (gym_id, created_at DESC)`:
  - the owner's list: `WHERE gym_id = ? AND status IN (…) ORDER BY created_at DESC`. The index already holds this gym's rows in newest-first order, so SQL Server reads from the top and stops at 200;
  - the per-gym daily limit: `WHERE gym_id = ? AND created_at >= <start of today>`, a range read on the same index.
- `ix_leads_gym_phone_created (gym_id, phone, created_at)`: the per-phone daily limit, `WHERE gym_id = ? AND phone = ? AND created_at >= ?`. All three columns are in the index, so the count never touches the table.

### `gym/GymRepository.findBySlug` + `GymService.findBySlug`
`SELECT * FROM gyms WHERE slug = ?`. `slug` already has a unique index (PRD-001), so this is one quick lookup. It returns the normal `GymDto`, which includes the UPI ID. That's why the public answer is built separately (next).

### `lead/` package (ARCHITECTURE.md already named it)
- **`Lead`** (entity): everything is `updatable = false` except `status` and `updated_at`. A request never changes after it's sent; only the owner's status moves. `createdAt` is set from the injected `Clock` in Java (not the DB default), so the "today" counts and tests use the same clock.
- **`LeadStatus`**: `NEW, CONTACTED, JOINED, LOST`.
- **`LeadRepository`** (method-name queries; Spring writes the SQL):
  - `findByIdAndGymId`: `WHERE id = ? AND gym_id = ?` (tenancy: another gym's id → empty → 404);
  - `findTop200ByGymIdAndStatusInOrderByCreatedAtDesc`: `SELECT TOP 200 … WHERE gym_id = ? AND status IN (?, ?) ORDER BY created_at DESC`;
  - `countByGymIdAndStatus`: the dashboard's "N new";
  - `countByGymIdAndPhoneAndCreatedAtGreaterThanEqual`, `countByGymIdAndCreatedAtGreaterThanEqual`: the two spam limits.
- **`LeadDtos`**:
  - `PublicGym` + `PublicPlan`: **only** what a visitor needs. No id, UPI ID or check-in code. Choosing fields one by one (instead of reusing `GymDto`) means a field added to the gym later can't leak onto the public page by accident.
  - `TrialRequest` with validation, plus `website`, the honeypot;
  - `LeadDto`, `StatusRequest`, `LeadSummary`.
- **`LeadService`**:
  - `publicPage(slug)`:
    1. find the gym by slug (404 "no gym at this link");
    2. get its non-archived plans through the existing `PlanService.list(gymId, false)`;
    3. sort them cheapest first;
    4. copy the allowed fields into `PublicGym`.
  - `requestTrial(slug, req)`, in this order:
    1. gym by slug (404);
    2. **honeypot**: if `website` has anything in it, return without saving. The controller still answers 201, so a bot can't tell it was caught. A real person never sees the field (the page hides it);
    3. preferred day between the gym's today and today + 14 (else 400 under `preferredDate`);
    4. normalise the phone (`PhoneNumbers.normalize` → `+91…`), so "98765 43210" and "+919876543210" count as the same person;
    5. **start of the gym's day** as an instant: `today.atStartOfDay(Asia/Kolkata).toInstant()`. "Today" means the gym's day, not UTC: midnight in India is 18:30 UTC the day before;
    6. ≥ 3 requests from this phone to this gym today → **429** "you've already asked today…";
    7. ≥ 10 requests from this IP today, any gym → **429** "too many requests from this network today…". (First built as "50 per gym", which let one person switch a gym's form off; see "Per-IP limits" below.)
    8. save as NEW.

    The limits are counted in the database (like the OTP limits in PRD-004), so they survive a restart and work with more than one server.
  - `list(gymId, filter)`: `OPEN` → {NEW, CONTACTED} (the default: things still to do), `ALL`, or one status; anything else → 400.
  - `setStatus(gymId, id, status)`: any status, any time (Q9). Hibernate saves the change when the transaction ends (dirty checking).
  - `summary(gymId)`: count of NEW.
- **`LeadController`**: public `GET /api/public/gyms/{slug}` and `POST /api/public/gyms/{slug}/trials` (201, empty body); owner-only `GET /api/app/leads?status=`, `GET /api/app/leads/summary` and `PUT /api/app/leads/{id}/status`, using `requireOwner` + `requireGymId`.

### API examples
```
GET /api/public/gyms/iron-house
→ 200 {"name":"Iron House","slug":"iron-house","addressLine":"12 MG Road","area":"","city":"Pune","pincode":"411001",
       "contactPhone":"+919876543210","openingHours":{…},
       "plans":[{"name":"monthly","durationCount":1,"durationUnit":"MONTHS","priceMinor":120000}, …]}

POST /api/public/gyms/iron-house/trials {"name":"Asha","phone":"9876543210","preferredDate":"2026-12-31","note":"evenings"}
→ 201
(4th time today) → 429 {"detail":"you've already asked today. the gym will call you soon."}

PUT /api/app/leads/<id>/status {"status":"CONTACTED"}   (owner token)
→ 200 {"id":"…","name":"Asha","phone":"+919876543210","preferredDate":"2026-12-31","note":"evenings","status":"CONTACTED",…}
```

### Tests (`LeadFlowTest`)
- **Public page:** cheapest plan first, archived plans hidden, no `upiId`, `checkinCode` or `id`; unknown slug → 404.
- **Trials:**
  - saved as NEW with the note; the summary says 1;
  - the honeypot answers 201 but saves nothing;
  - past dates, dates more than 14 days ahead, and a bad name or phone → 400;
  - the 4th request from a phone → 429;
  - after 50 in a day (47 rows inserted with SQL to get there fast) → 429;
  - unknown gym → 404.
- **Owner:**
  - CONTACTED clears the "new" count;
  - JOINED drops it from the open list and shows it under JOINED;
  - a bad filter → 400;
  - gym B sees none and gets 404 changing it;
  - a trainer gets 403.

---

## Review fixes after testing (2026-12-29)

A full test pass (all automated tests, about 100 end-to-end checks against the running API, and an independent code review) found these. Each one now has a test that failed before the fix.

### 1. Early renewal blocked the member's own check-in (`attendance/AttendanceService.memberCheckIn`)
- **Before:** it looked only at the member's **newest** plan (`ORDER BY end_date DESC`). An early renewal starts the day after the running plan ends (the default start), so the newest plan hadn't started yet, and the member got "your plan starts on 1 jan" while their current plan was still running.
- **Now:** it first asks for the plan **running today**: `MembershipRepository.findFirstByGymIdAndMemberIdAndStartDateLessThanEqualAndEndDateGreaterThanEqual`, which runs
  ```sql
  SELECT TOP 1 * FROM memberships
  WHERE gym_id = ? AND member_id = ? AND start_date <= :today AND end_date >= :today
  ```
  Plans never overlap (PRD-002 Q11), so there's at most one. If there is one, the member is checked in. Only when none covers today is the newest plan used, to explain why ("starts on…" or "ended on…"). The lookup lives in `MemberService.membershipOn` because memberships belong to the member package; attendance asks through the service, as before.

### 2. Parallel wrong OTP guesses didn't all count (`memberauth`)
- **Before:** `verify` read the code row (attempts = 0), compared, and on a mismatch did `attempts++` in Java. 20 guesses sent at the same moment all read 0 and all wrote 1, so the 5-try limit didn't hold. A test proved it: after 20 parallel wrong guesses the right code still signed in.
- **Now:** before comparing, every try uses one up with a single statement, `MemberOtpRepository.useOneTry`:
  ```sql
  UPDATE member_otps SET attempts = attempts + 1 WHERE id = ? AND attempts < 5
  ```
  The database reads and writes the count in one step and locks the row while doing it, so parallel requests queue up. If it changes 0 rows, no tries are left → 401. The right code counts as a try too, which is harmless (5 tries in total). `@Modifying(clearAutomatically = true)` makes JPA forget its cached copy, so the row is reloaded before `consume`.

### 3. Double taps on "record payment" / "log session" (`payment/PaymentService.record`, `pt/PtService.logSession`)
- **Before:** both did "read how much is left, then insert". Two taps at once both read the same number. In SQL Server this showed up as **deadlocks** (one request failed with an error) rather than overpaying, but that's still a broken button.
- **Now:** they read the row with a **lock**: `MembershipRepository.findForUpdateByIdAndGymIdAndMemberId` and `PtPackageRepository.findForUpdateByIdAndGymId`, both marked `@Lock(PESSIMISTIC_WRITE)`. Hibernate turns that into
  ```sql
  SELECT … FROM memberships WITH (UPDLOCK, HOLDLOCK, ROWLOCK) WHERE id = ? AND gym_id = ? AND member_id = ?
  ```
  - `UPDLOCK`: "I'm about to change things here", so a second request asking for the same lock waits;
  - `HOLDLOCK`: keep the lock until the transaction ends (after the insert);
  - `ROWLOCK`: lock just this one row, not the table.

  The second tap waits a few milliseconds, then sees the first payment or session and gets the normal 400/409. The `findForUpdate…` name works because Spring Data ignores the words between `find` and `By`.
- Tests send 8 at once: exactly one payment goes through; a 2-session package ends with exactly 2 sessions.

### 4. Web
- `AuthProvider.signedIn` now clears the query cache, as sign-out does. Otherwise a trainer accepting an invite on the owner's phone briefly saw the owner's cached screens.
- `useIsOwner()` is true only when the role is known to be OWNER. "Not loaded yet" no longer counts as owner.
- Removing a plan also refreshes the fees data, so the dues list doesn't show a removed plan.

### Checked and left as decided
- A plan starting in the future shows as ACTIVE (PRD-002 Q10).
- PT sales and payments may be dated in the past (PRD-003, for moving over from a paper register).

---

## Per-IP limits (2026-12-29, after testing)

**The problem.** The limits were keyed on the thing being protected, so a stranger could use them up:
- **OTP:** 5 codes an hour *per number*, and only the newest code worked. A stranger asking for your number 5 times both replaced your code and used your hour.
- **Trials:** 50 requests a day *per gym*. 50 scripted requests switched the gym's form off until midnight.

**The fix: also count by who is asking (their IP address).**
- **V9** adds `request_ip NVARCHAR(45)` (45 characters fit the longest IPv6 address) to `member_otps` and `leads`, plus indexes `(request_ip, created_at)` so "how many from this IP since…" is a range read.
- **Where the IP comes from:** the controller passes `HttpServletRequest.getRemoteAddr()`, the address of whoever opened the connection. In production a proxy sits in front and every connection would come from the proxy, so `application.yml` sets `server.forward-headers-strategy: native`. Tomcat then reads the visitor's real address from the proxy's `X-Forwarded-For` header, but **only if the proxy itself has a private address** (10.x, 192.168.x, 127.x…). A visitor who sends that header themselves is ignored, so they can't fake a new IP for every request.

**OTP (`MemberAuthService.requestCode(phone, ip)`), checked in this order:**
1. the 30-second gap, now per number **and** IP: `findFirstByPhoneAndRequestIpOrderByCreatedAtDesc`;
2. 5 an hour per number and IP (`countByPhoneAndRequestIpAndCreatedAtAfter`), or 15 an hour per number from all IPs (`countByPhoneAndCreatedAtAfter`, the SMS cost cap) → "too many codes for this number";
3. 20 an hour per IP across all numbers (`countByRequestIpAndCreatedAtAfter`) → "too many codes asked from this network". This stops one machine sending codes to hundreds of numbers;
4. save the code with the IP.

**OTP (`verify`): any open code works.**
- It loads every code of the number that can still be tried:
  ```sql
  SELECT * FROM member_otps
  WHERE phone = ? AND consumed_at IS NULL AND expires_at > ? AND attempts < 5
  ORDER BY created_at DESC
  ```
  and compares the typed code's HMAC with each (`MessageDigest.isEqual`, a comparison that takes the same time whatever the input). So a newer code someone else asked for doesn't cancel yours.
- **Wrong code:** `useOneTryOnOpenCodes` runs `UPDATE member_otps SET attempts = attempts + 1 WHERE phone = ? AND consumed_at IS NULL AND expires_at > ? AND attempts < 5`. Every open code loses a try, so 5 wrong guesses still end them all; more open codes doesn't mean more guesses.
- **Right code:** `useOneTry` on that code (atomic, as before), then consume it.

**Trials (`LeadService.requestTrial(slug, req, ip)`):** 3 per phone per gym per day (as before), plus 10 per IP per day across all gyms (`countByRequestIpAndCreatedAtGreaterThanEqual`). The per-gym cap is gone: a flood now only adds rows to the owner's list, and never stops real visitors.

**Tests:**
- Each test asks from its own made-up `10.x.x.x` IP (`MockMvc … .with(r -> { r.setRemoteAddr(ip); return r; })`), so counts never carry over between tests.
- A stranger's 5 requests from another IP don't block the member, and the member's older code still signs in.
- One IP is stopped after 20 numbers; one number after 15 codes from 15 IPs.
- After 10 trial requests from one IP the 11th is refused, and a new IP gets through.

**Known limits:**
- Someone with many IPs can still reach a number's 15/hour cost cap.
- 5 wrong guesses still end a number's open codes (true of any code limit).

---

## PRD-010 backend: brand and personal colours

### The idea
A gym can have its brand colours (set by the owner) and anyone can have personal colours. Each is four optional colours: **main** and **accent**, for **light** and **dark**. The server only stores and checks them; the web app works out what each person sees.

### `db/migration/V10__colours.sql`
The same four columns are added to three tables: `gyms` (the brand), `staff` and `members` (personal):
```sql
ALTER TABLE gyms ADD
    light_main   NVARCHAR(7) NULL CONSTRAINT ck_gyms_light_main
                 CHECK (light_main LIKE '#[0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]'),
    light_accent …, dark_main …, dark_accent …;
```
- `NULL` means "not set": spotr then falls back (personal → gym → default).
- The **CHECK** uses `LIKE` with character ranges: `#` followed by exactly six characters, each from `0-9` or `a-f`. A pattern with seven fixed positions also rejects shorter and longer text. So even a bug or a hand-written SQL statement can't store "red" or "#12345"; a test proves the database refuses it.
- `NVARCHAR(7)`, not `CHAR(7)` as the PRD first said: Hibernate maps `String` to NVARCHAR in this project (`use_nationalized_character_data`), so this needs no special mapping.
- Same column names on every table, so one Java type maps them all.

### `common/Colours.java` (one value type, two jobs)
- A Java **record** with four `String`s, marked **`@Embeddable`**. JPA then stores its four fields as four columns of whichever entity holds it (`@Embedded private Colours colours;` in `Gym`, `Staff`, `Member`). There's no separate table and no id: it's a value, like an address.
- The same record is the **request and response body** of the colour endpoints: it has no identity and nothing secret in it.
- `@Pattern(regexp = "^#[0-9a-f]{6}$")` on each field gives a 400 with "pick a colour like #1a2b3c" before anything reaches the database.
- The **compact constructor** cleans every value first: blank → `null`, `"#C8102E "` → `"#c8102e"`. So "#AABBCC" is accepted and stored lowercase, which is the one spelling the check and the database expect.
- `Colours.orNone(c)`: when all four columns are NULL, JPA gives back `null` for the whole embedded value; the getters turn that into `NONE` so callers never deal with null.

### Endpoints
| Method | URL | Who | What |
|---|---|---|---|
| PUT | `/api/app/gym/colours` | owner (`requireOwner`) | the gym's brand → returns the gym (`GymDto`) |
| PUT | `/api/app/me/colours` | any staff, only themselves (`staffId` from the token) | personal → returns the colours |
| PUT | `/api/me/colours` | the member, only themselves (`memberId` from the member token) | personal → returns the colours |

- Sending `{}` (or all blanks) clears: back to the gym's colours, or to the default.
- The colours also ride along on the responses the screens already load: `GymDto.colours` (so on `/api/app/me` and `/api/me`), `StaffDto.colours`, `MemberHome.colours`, and `PublicGym.colours` (only the gym's: a visitor has no personal colours).
- **Tenancy:** every endpoint gets the gym or the person from the token, never from the URL, so nobody can name another gym or another person.

```
PUT /api/app/gym/colours   {"lightMain":"#C8102E","lightAccent":"#1d3557","darkMain":null,"darkAccent":null}
→ 200 {…gym…, "colours":{"lightMain":"#c8102e","lightAccent":"#1d3557","darkMain":null,"darkAccent":null}}

PUT /api/app/gym/colours   {"lightMain":"red"}
→ 400 {"errors":{"lightMain":"pick a colour like #1a2b3c"}}
```

### Where the logic lives, and why
- **Server:** only "store, validate, scope to the right gym or person". It doesn't need to know about themes or contrast.
- **Web, `lib/colours.ts`:** which colours win, and making any colour readable. That depends on the theme showing on this device right now, which only the browser knows.

### Tests (`ColoursFlowTest`)
- The owner sets gym colours: stored lowercase, seen by a trainer on `/api/app/me` and on the public page. A trainer gets 403 changing them, and `{}` resets them.
- A trainer and a member each set their own colours; the owner's are untouched. The member sees both their own and the gym's (for "use gym colours"). A member gets 403 on the gym's colours.
- "red", "#12345", "#1234567", "#gggggg" and "12345a" → 400. A blank is accepted and means "not set". The database CHECK refuses "red" even when written straight to SQL.
- Gym B's colours never appear on gym A's public page.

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

### PRD-002 frontend (short, as agreed: the backend is the focus)
- **`lib/money.ts`**: `formatRupees(paise)` → "₹1,200" / "₹1,00,000" / "₹350.50" (Indian grouping via `Intl.NumberFormat('en-IN')`); `parseRupees(text)` turns what the owner types into paise using whole-number maths (no floating point); `rupeesInput(paise)` fills an edit box.
- **`lib/dates.ts`**: dates stay as `"YYYY-MM-DD"` text. `gymToday()` (India's date), `addDays`, `addMonths` (same month-end rule as Java's `plusMonths`), `membershipEnd` (mirrors `MembershipDates.endDate`, for the live "ends …" preview), `formatDate` ("14 feb" / "14 feb 2027"), `formatDuration`, `statusLabel` ("expires in 3 days", "expired 5 days ago"). Both files have Vitest tests (`npm test`), including the same date cases as the Java tests.
- **`components/SelectField`**: a dropdown with the same label/error layout as `TextField`.
- **`features/plans/`**: `api.ts` (`usePlans`, `useSavePlan`, `useSetPlanArchived`), `PlansPage` (list + archived section with restore), `PlanFormPage` (add/edit, price in ₹, archive).
- **`features/members/`**: `api.ts` (list with "load more" via `useInfiniteQuery`, summary, detail, and mutations that refresh everything under `['members']`), `MembersPage` (search, chips and sort kept in the URL so dashboard cards link to a filter), `MemberNewPage`, `MemberPage` (latest plan, history, start a plan, remove latest, archive/restore), `MemberEditPage`, `MemberDetailsFields` + `memberForm.ts` (shared fields and checks), `MembershipFields` (plan + start date + live preview, used by add and start), `StatusBadge` (word + colour).
- **Shell:** "members" enabled in the nav, "plans" under more, three count cards on the dashboard, new routes in `AppRoutes`. `Button` gained a `danger` style for archive actions.

### PRD-003 frontend (short)
- **`lib/upi.ts`**: `upiAmount(paise)` → "600.00" (UPI wants two decimals, no commas); `upiLink({ upiId, gymName, amountMinor, note })` builds `upi://pay?pa=…&pn=…&am=…&cu=INR&tn=…` with every value URL-encoded (a gym called "Iron & Steel" would otherwise break the link at the "&").
- **`lib/whatsapp.ts`**: `whatsappLink(phone, text)` → `https://wa.me/91…?text=…`; `dueMessage`, `endingMessage`, `expiredMessage` build the three reminder texts (first name as typed, friendly wording, UPI ID only if the gym has one). Both files are unit-tested (`links.test.ts`).
- **`components/UpiQr`**: draws the UPI link as a QR with the `qrcode` package: black on a white square, whatever the dark theme, because phone cameras read black-on-white most reliably.
- **`features/members/PaymentPanel`** (+ `MoneyLine`): "due · paid · ₹… left", record payment (amount defaults to the balance, UPI/cash, date, note), UPI QR, WhatsApp reminder, payment list with "void" (asks for a reason).
- **`MembershipFields` + `memberForm.buildMembership`**: joining fee and discount (folded away), "payment now" (UPI / cash / not paid yet; empty amount = the full total), and the preview "ends … · ₹… due".
- **`MemberPage`**: money and payments under every plan; "renew / start a plan" (`?renew=1` opens it with the same plan picked); "remind: plan ending/ended". "Remove latest plan" only shows when it has no payments.
- **`features/fees/`**: `api.ts` (`useDues`, `useFeeSummary`, `useMonthPayments`) and `FeesPage` with the tabs due · collected (month picker, total/UPI/cash) · renewals (reuses the member list with remind + renew). "fees" is enabled in the nav; the dashboard shows "collected this month" and "due".

### PRD-004 frontend (short)
- **`lib/api.ts`** now holds **two** in-memory tokens, staff and member (decision Q11). `realmOf(path)` picks one: `/me…` and `/auth/member…` → member, everything else → staff. Each has its own refresh (`/auth/staff/refresh` or `/auth/member/refresh`) and its own "session lost" handler. Existing staff code didn't change because staff is the default. Tested in `api.test.ts`.
- **`features/member-area/`** (lazy-loaded as its own ~9 kB file, so members never download the owner dashboard):
  - `MemberAuthProvider` + `useMemberAuth`: the member's own signed-in state, restored once per page load from the `spotr_mrt` cookie.
  - `MemberSignInPage`: number → 6-digit code (`autoComplete="one-time-code"` lets phones fill it from the SMS; 30-second resend countdown) → pick a gym if the number is at several.
  - `MemberHomePage`: big "20 days left" (or "ends today", "ended 5 days ago", "starts …"), status, plan dates, "₹700 left to pay" with a **pay by UPI** link (or the renewal price), payments, gym card (address, today's and the week's timings, call and WhatsApp), sign out.
  - `MemberArea`: the `/me` and `/me/signin` routes with redirects for signed-in/out.

### PRD-005 frontend (short)
- **`components/QrImage`** (was `UpiQr`, renamed because the check-in poster needs the same QR: reuse instead of a second component).
- **`lib/whatsapp.missYouMessage`**: "hi Asha, we miss you at iron house! see you soon? 💪" (tested).
- **`features/attendance/`**: `api.ts` (`useToday` refreshes every minute, `useInactive(days)`, `useCheckinCode`, `useNewCheckinCode`) and `CheckInsPage` with tabs today (count + "07:42 · Asha · scanned/desk"), inactive (7/14/30 days, call + WhatsApp) and poster (gym name + QR + "scan to check in", **print** with `window.print()`; `print:hidden` hides the nav and buttons on paper; **new code** asks first).
- **`features/member-area/CheckInPage`** (`/me/checkin?c=…`): checks in once on arrival (a `useRef` stops React's development double-run from sending it twice), then a big ✓ with a 300 ms scale-and-fade (`@keyframes checkin` in `index.css`, shortened by the reduced-motion rule), "already checked in today", or the reason it can't.
- **Sign-in return:** signed out, `/me/checkin?c=…` sends you to `/me/signin?next=…`; after signing in you land back on the check-in. `next` is only followed if it starts with `/me/`, so a link can't bounce someone to another website. (The browser check caught a bug here: the sign-in route's own "already signed in → /me" redirect won the race against the page's `navigate(next)`, so that redirect now honours `next` too.)
- **Member page:** "checked in today ✓ · 11 visits this month". **Owner member page:** "last visit 27 dec · 11 this month" with "check in now" / "undo". **Dashboard:** "N checked in today". "check-ins" enabled in the nav.

### PRD-006 frontend (short)
- **Who sees what:** `useIsOwner()` (in `features/auth/api.ts`) reads the role from `/api/app/me`. Screens only *hide* what a trainer can't do; the API refuses it anyway (403), so hiding is for tidiness, not security.
- **Nav:** "fees" is marked `ownerOnly` and filtered out for trainers. **Home:** owners get the dashboard, trainers get `TrainerHome` ("my clients": each PT client with sessions left). **More:** owners get plans, gym details, trainers; trainers get "my shifts" (read-only).
- **`features/trainers/`:** `TrainersPage` (invite form → one-time link with "send on WhatsApp" and "copy"; each trainer with "shifts", which reuses the gym's `OpeningHoursEditor`, and "turn off/on" with a confirm), `JoinPage` at `/join/:token` (public: shows "join <gym> as a trainer", the trainer picks email + password, then they're signed in and land on `/app`).
- **Member page:** trainers see the dues line read-only and no payment, edit, archive or plan buttons. **`PtSection`** lists packages ("10 sessions with Meera · 8 left"), "log session" (owner, or the package's own trainer), "remove" on today's sessions, and (owner) "sell PT package" (trainer, sessions, price, UPI/cash, "PT is paid upfront").
- **Fixed on the way:** the open/closed switch in `OpeningHoursEditor` had its knob drawn 20px too far right (no `left`, so the browser placed it after the track's start), covering the "open" label. `left-0` fixes it for gym timings and shifts.

### PRD-007 frontend (short)
- **`features/public-page/PublicGymPage`** at `/g/:slug`: public, outside every sign-in guard, no app nav.
  - Shows the gym name, address, a green "open now" / "closed now", call and WhatsApp buttons, plans (cheapest first, tabular prices), the week's timings with today in bold, and the "try it free" form. "made with spotr." sits in the footer.
  - The browser tab title becomes "<gym> · spotr".
  - The form checks name, phone and day itself first, then shows "done! <gym> will call you on +91 98333 00044 to fix a time.".
  - The honeypot `website` input is moved off-screen and hidden from screen readers (`aria-hidden`, `tabIndex -1`), so only bots fill it in.
- **`gym/openingHours.ts`** now holds `dayKeyOf`, `hoursText` (moved here from the member home page, which used them first; also used for "my shifts") and the new **`openNow`**, which reads the time in Asia/Kolkata with `Intl.DateTimeFormat`, so "open now" is right even on a phone set to another time zone (tested).
- **`lib/api.ts` `readBody`**: reads the response as text and parses JSON only if there is any. Before, only 204 was treated as "no body", so the trial endpoint's empty 201 would have crashed (tested).
- **`features/leads/LeadsPage`** (`/app/leads`, more → trial requests): filter chips (open, joined, lost, all) kept in the URL; each request with a "new" tag, phone, day, note, a status select, call, WhatsApp (`trialMessage`: "hi Asha, this is iron house. you asked for a free trial on 31 dec. what time suits you?"), and **add as member**.
- **Add as member:** opens `/app/members/new?name=&phone=&lead=`. `MemberNewPage` fills the form from those, and after the member is saved it marks the request JOINED. If that last call fails, the member is still saved and the request just stays open.
- **Dashboard:** the public link is now a real link (opens in a new tab); "N new trial requests" appears when there are any; the "what's next" line is gone.

### PRD-009 frontend: light and dark theme (short)
- **Master colours:** THEME.md §2 lists every colour for dark and light side by side, with measured contrast. `index.css` mirrors it: the `@theme` block holds the dark values (the default), and `:root[data-theme="light"]` overrides the same variables. Because every Tailwind class reads those variables, no component needed a separate light style.
- **Lime has two jobs now:** `fr` fills shapes (buttons, selected chips) and stays lime in both themes; the new `accent` is lime when it must be *read* (links, active nav, focus ring). In light it becomes dark olive, because lime text on white is 1.18:1. In light, lime fills also get a thin darker ring (`shadow-fr`) so their shape shows on the off-white page.
- **`lib/theme.ts`:** `readTheme` (saved choice, default "system", safe if storage is blocked), `saveTheme`, `resolveTheme` (system → the device setting), `applyTheme` (sets `data-theme` on `<html>` and tints the phone's browser bar from `--color-ink`), `followSystemTheme` (run once in `main.tsx`: when the choice is "system", follow the device live).
- **No flash:** a few lines in `index.html` pick the theme before anything is drawn; React loads later.
- **Native controls:** `color-scheme` on `<html>` follows the theme, so date, time and select pickers match. The 9 hard-coded `[color-scheme:dark]` were removed.
- **`components/ThemeSwitch`:** "appearance: system · light · dark" on the more page (owners and trainers) and under the gym card on the member page.

### PRD-010 frontend: colours (short)
- **`lib/colours.ts`** (pure, unit-tested):
  - `contrast` is the WCAG formula;
  - `readableOn` shifts a colour lighter or darker in small steps, same hue, until it reads at 4.5:1 on that theme's hardest background (`surface-2`);
  - `onColour` picks black or white text for a fill;
  - `suggestAccents` rotates the hue (complementary, split, analogous), or for black/white/grey offers lime, coral, gold and sky; every suggestion is made readable;
  - `resolveColours` decides what wins: personal (if any set, both themes) → gym → default, and an empty theme reuses the other one;
  - `cssVars` turns a pick into the four CSS variables, adding a ring when a fill disappears into the page.
- **`lib/theme.ts`:** `applyTheme` now also puts those variables on `<html>` (inline, so they win over `index.css`), or removes them for the default. `setActiveColours` is called by **`lib/useBrandColours`**, a hook used by the staff shell (personal + gym), the member area (personal + gym) and the public page (gym only). Leaving those screens returns to the default.
- **`components/ColourSettings`:**
  - light and dark tabs;
  - the phone's own colour picker (`<input type="color">`);
  - "goes well with" swatches;
  - a live preview of the tab's theme (its own page colours, even while the app shows the other theme);
  - save, plus reset ("reset to default" for the gym, "use gym colours" for a person).

  It appears in gym settings (brand colours), and folded under "my colours" on the more page and the member page.
- **Default:** light is now black buttons with lime text (THEME.md §2), because lime on the light page was only 1.18:1.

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

### Backend added in PRD-002 (`spotr-api/src/main/java/com/spotr/…`)

**`config/TimeConfig`**
- `clock()` (bean): the app's clock; tests can replace it.
- `gymToday(clock)`: today's date in Asia/Kolkata.

**`auth/JwtService`** (added)
- `requireOwner(jwt)`: 403 unless the caller is the owner.
- `requireGymId(jwt)`: the token's gym, or 404 "set up your gym first".

**`plan/DurationUnit`**: `DAYS` / `MONTHS`; `max()` → 365 / 24.

**`plan/Plan`** (entity): `new Plan(gymId)`, `setDetails(name, count, unit, priceMinor)`, `setArchived(flag)`.

**`plan/PlanRepository`**: `findByIdAndGymId`, `findAllByGymIdAndArchivedOrderByNameAsc`, `existsByGymIdAndNameAndArchivedFalse`, `existsByGymIdAndNameAndArchivedFalseAndIdNot` (SQL shown in the PRD-002 backend section).

**`plan/PlanDtos`**: `PlanRequest` (trims the name), `PlanDto.from(plan)`.

**`plan/PlanService`**
- `list(gymId, archived)`, `create(gymId, req)`, `update(gymId, planId, req)`, `archive(gymId, planId)`, `restore(gymId, planId)`.
- `forNewMembership(gymId, planId)`: the gym's own non-archived plan.
- `load` (private): by id and gym, else 404. `checkDuration` (private): unit-specific maximum.

**`plan/PlanController`**: `list`, `create`, `update`, `archive`, `restore`; `gym(jwt)` (private) = owner check + gym from token.

**`member/MembershipDates`**: `endDate(start, count, unit)`, `defaultStart(today, latestEnd)`, `startProblem(start, today, latestEnd)`.

**`member/Member`** (entity): `new Member(gymId)`, `setDetails(...)`, `setArchived(flag)`.

**`member/Membership`** (entity): `new Membership(member, plan, startDate, createdBy)` copies the plan and computes the end date; never updated.

**`member/MembershipRepository`**: `findAllByGymIdAndMemberIdOrderByEndDateDesc`, `findFirstByGymIdAndMemberIdOrderByEndDateDesc`, `findByIdAndGymIdAndMemberId`.

**`member/MemberRepository`**
- `findByIdAndGymId`, `findByGymIdAndPhone`.
- Native SQL built from `CURRENT` + `FILTERS` + `SORT_AND_PAGE`: `findPage`, `countPage`, `summary`, `statusOf`. Projections `MemberRowView`, `SummaryView`.

**`member/MemberDtos`**: `MemberRequest` (trims, blanks → null), `MembershipRequest`, `MembershipDto.from`, `MemberDetail`, `MemberRow`, `MemberPage`, `MemberSummary`.

**`member/MemberService`**
- `create`, `update`, `setArchived`, `startPlan`, `removeMembership`, `get`, `list`, `summary`.
- Private: `addMembership` (plan check, default start, start rules, save), `apply` (birth year check, normalise emergency phone), `checkPhoneFree` (409 messages), `detail` (flush, history, status from SQL), `load` (by id and gym), `escapeLike` (make `%` `_` `[` literal).

**`member/MemberController`**: `list`, `summary`, `create`, `get`, `update`, `archive`, `restore`, `startPlan`, `removeMembership`; `gym(jwt)` (private).

### Web added in PRD-002
- `lib/money.ts`: `formatRupees`, `parseRupees`, `rupeesInput`. `lib/dates.ts`: `gymToday`, `addDays`, `addMonths`, `membershipEnd`, `daysBetween`, `formatDate`, `formatDuration`, `statusLabel`.
- `components/SelectField`; `Button` `danger` variant.
- `features/plans/`: `usePlans`, `useSavePlan`, `useSetPlanArchived`; `PlansPage` (+ `PlanSummary`), `PlanFormPage` (+ `PlanForm`, `check`).
- `features/members/`: `useMembers`, `useMemberSummary`, `useMember`, `useCreateMember`, `useUpdateMember`, `useSetMemberArchived`, `useStartPlan`, `useRemoveMembership` (+ private `useMemberMutation`); `memberForm.ts` (`EMPTY_DETAILS`, `detailsFrom`, `checkDetails`, `detailsBody`); `MemberDetailsFields`, `MembershipFields`, `StatusBadge`, `MembersPage`, `MemberNewPage`, `MemberEditPage` (+ `EditForm`), `MemberPage` (+ `MemberView`, `StartPlanForm`, `defaultStart`).

### Added in PRD-003
**Backend:** `common/Money.rupees` (+ private `indianGrouping`); `payment/PaymentMethod`; `payment/Payment` (constructor, `markVoided`); `payment/PaymentRules.check`, `checkAdjustments`; `payment/PaymentRepository` (`findByIdAndGymId`, `findAllByGymIdAndMembershipIdIn…`, `existsByGymIdAndMembershipId`, `paidFor`, `dues`, `dueTotals`, `monthTotals`, `monthPayments`); `payment/PaymentService` (`record`, `voidPayment`, `dues`, `summary`, `monthPayments`, private `parseMonth`); `payment/PaymentController` (`record`, `voidPayment`, `dues`, `summary`, `payments`); `payment/PaymentDtos`; `member/Membership.dueMinor`; `member/MemberService.membershipOf` (+ changed `addMembership`, `removeMembership`, `detail`); `member/MemberDtos.MembershipDto.from(m, payments)`.
**Web:** `lib/upi.ts` (`upiAmount`, `upiLink`), `lib/whatsapp.ts` (`whatsappLink`, `dueMessage`, `endingMessage`, `expiredMessage`), `components/UpiQr`, `features/members/PaymentPanel` (+ `MoneyLine`, `QrBox`, `RecordForm`), `memberForm` (`emptyMembership`, `totalDue`, `buildMembership`), `members/api` (`useRecordPayment`, `useVoidPayment`), `features/fees` (`useDues`, `useFeeSummary`, `useMonthPayments`, `FeesPage` + `DueTab`, `CollectedTab`, `RenewalsTab`, `recentMonths`).

### Added in PRD-004
**Backend:** `memberauth/MemberOtp` (`usable`, `failedAttempt`, `consume`), `MemberOtpRepository`, `MemberRefreshToken`, `MemberRefreshTokenRepository` (`revokeIfActive`), `SmsSender`, `DevSmsSender.send`, `MemberAuthService` (`requestCode`, `verify`, `refresh`, `logout`, `issue`, `hmac`), `MemberAuthController` (`requestCode`, `verify`, `refresh`, `logout`, private `withCookie`, `cookie`), `MemberAuthDtos`; `member/MemberHomeController.home`; `MemberService.signInChoices`, `activeMember`, `home`; `MemberRepository.findAllByPhoneAndArchivedFalse`; `PlanService.currentPrice`; `JwtService.issueMember`, `memberId`; `RefreshTokenService.newRawToken`, `hash` (now public); `PhoneNumbers.mask`.
**Web:** `lib/api.ts` (`realmOf`, realm-aware `setAccessToken`, `setOnSessionLost`, `refreshSession`, `api`); `features/member-area` (`requestCode`, `verifyCode`, `memberLogout`, `useMemberHome`, `MemberAuthProvider` + `restoreOnce`, `useMemberAuth`, `MemberSignInPage`, `MemberHomePage` + `BigDays`, `Home`, `GymCard`, `dayKeyOf`, `hoursText`, `MemberArea` + `MemberRoutes`).

### Added in PRD-005
**Backend:** V6; `attendance/CheckInSource`, `CheckIn`, `CheckInRepository` (`findByGymIdAndMemberIdAndCheckedInOn`, `countBy…Between`, `findFirstBy…Desc`, JPQL `forDay`), `AttendanceService` (`memberCheckIn`, `staffCheckIn`, `undoToday`, `today`, `inactive`, private `checkInToday`), `AttendanceController` (`memberCheckIn`, `staffCheckIn`, `undoToday`, `today`, `inactive`, `code`), `AttendanceDtos`; `gym/GymService` (`checkinCode`, `regenerateCheckinCode`, `gymIdForCheckinCode`, `newCheckinCode`), `GymController.regenerateCheckinCode`, `GymRepository.findByCheckinCode`, `Gym.checkinCode`; `member/MemberRepository` (`CURRENT_FROM`, `inactive`), `MemberService` (`member`, `latestMembership`, `inactive`); `common/Dates.shortDate`.
**Web:** `components/QrImage`; `lib/whatsapp.missYouMessage`; `features/attendance` (`useToday`, `useInactive`, `useCheckinCode`, `useNewCheckinCode`, `CheckInsPage` + `TodayTab`, `InactiveTab`, `PosterTab`); `features/member-area` (`checkIn`, `CheckInPage`, `MemberArea` next-redirect); `members/api` (`useStaffCheckIn`, `useUndoCheckIn`).

### Added in PRD-006
**Backend:** V7; `staff/Staff` (`trainer`, `setActive`, `setShifts`), `StaffRepository` (`findByIdAndGymId`, `findAllByGymIdAndRoleOrderByNameAsc`); `auth/StaffAuthService` (`requireActive`, `startSession`), `StaffAuthController.acceptInvite`; `trainer/TrainerInvite` (`usable`, `accept`), `TrainerInviteRepository`, `TrainerService` (`invite`, `inviteInfo`, `accept`, `list`, `setActive`, `setShifts`, `trainer`, `me`), `TrainerController`, `TrainerDtos`; `pt/PtPackage`, `PtSession`, `PtPackageRepository`, `PtSessionRepository`, `PtReader.forMember`, `PtService` (`sell`, `logSession`, `deleteSession`, `mine`), `PtController`, `PtDtos`; `payment/Payment.forPtPackage`, `PaymentRepository.monthPayments` (LEFT JOINs).
**Web:** `features/auth/api.useIsOwner`; `features/trainers` (`useTrainers`, `useInviteTrainer`, `useSetTrainerActive`, `useSetShifts`, `useMyTrainer`, `useMyClients`, `inviteInfo`, `acceptInvite`, `TrainersPage` + `InviteForm`, `TrainerRow`, `JoinPage`); `members/api` (`useSellPt`, `useLogPtSession`, `useDeletePtSession`), `PtSection` + `SellForm`; `app-shell/TrainerHome`, `MorePage.MyShifts`, `AppRoutes.Home`.

### Added in PRD-007
**Backend:** V8; `lead/Lead` (`setStatus`), `LeadStatus`, `LeadRepository`, `LeadService` (`publicPage`, `requestTrial`, `list`, `setStatus`, `summary`, private `gym`), `LeadController` (`publicPage`, `requestTrial`, `list`, `summary`, `setStatus`, `ownerGym`), `LeadDtos` (`LeadDto.of`); `gym/GymRepository.findBySlug`, `GymService.findBySlug`.
**Web:** `lib/api.readBody`; `lib/whatsapp.trialMessage`; `gym/openingHours` (`dayKeyOf`, `hoursText` moved here; new `openNow`); `features/public-page` (`usePublicGym`, `useRequestTrial`, `PublicGymPage` + `GymPage`, `TrialForm`); `features/leads` (`useLeads`, `useLeadSummary`, `useSetLeadStatus`, `LeadsPage` + `LeadRow`); `MemberNewPage` prefill + mark joined; dashboard trial card.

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

### 15. PRD-002 started: grill, plan, first backend pieces (2026-12-29)
- PRD-002 drafted; Q1–Q4 answered by the user, Q5–Q22 decided by Claude at the user’s request and reviewed by the user; build plan approved.
- Migration V3 (plans, members, memberships), `TimeConfig`, the shared owner/gym checks in `JwtService`, and the date rules in `MembershipDates` with tests.

### 16. PRD-002 backend: plans, members, status SQL (2026-12-29)
- Added `plan/` and `member/` (entities, repositories, services, controllers, DTOs) and the native status SQL shared by the list, filters, counts and member page.
- 47 backend tests pass against the local SQL Server; test data is removed afterwards (only the user's own account from 24 Dec remains).

### 17. PRD-002 web: plans and members screens (2026-12-29)
- Added Vitest with tests for money and dates, the plans and members screens, dashboard counts, and enabled "members" in the nav.
- Browser check at 375px and 1280px with a throwaway test gym (the user's own signed-in session was left untouched). Two small fixes came out of it: archive buttons now use a red `danger` style, and the member page says "latest plan" (a plan that hasn't started yet shows "starts …").

### 18. PRD-002 done (2026-12-29)
- The user confirmed PRD-002 as Done. Next: PRD-003 (fees and renewals).

### 19. PRD-003 backend: payments, dues, monthly collection (2026-12-29)
- Built under the user's non-stop delegation (PRD-003 §9 logs every decision with its reason).
- Migration V4 (fee/discount on memberships, `payments`), `payment/` package, `Money.rupees` with Indian grouping (Java's NumberFormat couldn't do lakhs, caught by a test), payments in the member page, removal blocked for plans with payments.
- 55 backend tests pass.

### 20. PRD-003 web: payments, QR, reminders, fees screen (2026-12-29)
- Added `qrcode` (decision Q13), UPI and WhatsApp link builders with tests, the payment panel, fee/discount/payment in the plan form, the fees screen and dashboard money cards; "fees" enabled in the nav.
- Browser check at 375px and 1280px with a throwaway gym (deleted afterwards; the user's session untouched): dues ₹1,200 / ₹700 (fee and partial payment correct), collected ₹4,400.50 = UPI ₹3,400.50 + cash ₹1,000, member money line, reminder link. The QR was checked by running the same library call in the browser, because the token-swap trick keeps the user's own gym (no UPI ID) in the page's cached gym details.
- PRD-003 built, waiting for the user's review.

### 21. PRD-004 backend: member sign-in with a code, member page API (2026-12-29)
- Migration V5 (`member_otps`, `member_refresh_tokens`), `memberauth/` package (HMAC codes, DB-based limits, `SmsSender` + dev sender), member tokens, `GET /api/me`, security split between member and staff tokens.
- 61 backend tests pass.

### 22. PRD-004 web: member sign-in and member page (2026-12-29)
- Two sign-in realms in `lib/api.ts`, the lazy `/me` area, sign-in with a code, the member page.
- Browser at 375px with a throwaway gym: code read from the dev SMS log line, sign-in, "20 days left", "pay ₹700 by UPI" (link checked), payment, today's timings, reload stays signed in, sign out; the owner's own session in the same browser was unaffected. Test data, codes and member tokens deleted afterwards.
- Phone masking switched from "•" to "*" because the Windows console showed the dots as "?".
- PRD-004 built, waiting for the user's review.

### 23. PRD-005 backend: check-ins, poster code, inactive members (2026-12-29)
- Migration V6 (gym check-in codes with a backfill for existing gyms, `check_ins`), `attendance/` package, visit numbers on both member pages, the inactive-members SQL reusing the status piece (split into `CURRENT_FROM` + `CURRENT`).
- The "today" list started as native SQL and failed on SQL Server's `DateTimeOffset` type; rewritten in JPQL (decision Q14).
- 66 backend tests pass.

### 24. PRD-005 web: check-ins screen, poster, member check-in (2026-12-29)
- Check-ins screen (today, inactive, printable poster), member check-in page with sign-in return, visit numbers, dashboard card, nav.
- Browser: poster link signed out → sign-in → back to check-in → "you're checked in · visit 1"; repeat → "already"; wrong code → "different gym"; owner today list (12:58 · Asha · scanned) and poster at 1280px. Caught and fixed the sign-in return race. Test data deleted; the user's session untouched.
- PRD-005 built, waiting for the user's review.

### 25. PRD-006 backend: trainers, invites, permissions, PT packages (2026-12-29)
- Migration V7, `trainer/` and `pt/` packages, trainer permissions across the controllers, PT payments in the same `payments` table.
- Two lessons: Spring Data doesn't scan repository interfaces nested inside a class; and `@Valid` runs before a method's owner check (400 before 403 for invalid bodies).
- 71 backend tests pass.

### 26. PRD-006 web: trainers screen, join page, trainer view, PT section (2026-12-29)
- Built the screens above. Build, lint and 17 web tests pass.
- Browser check with a throwaway gym: join page, trainers list with a pending invite, shifts editor, PT card (log a session: 9 → 8 left), sell form; as the trainer: no fees in the nav, "my clients", "my shifts", read-only money on the member page, 375px with no sideways scroll.
- Found and fixed the switch knob bug in `OpeningHoursEditor` (also on gym settings).

### 27. PRD-007 backend: public gym page, trial requests, leads (2026-12-29)
- V8 `leads` table with two indexes, each matched to one query; `lead/` package; `GymService.findBySlug`.
- The public answer is its own DTO with hand-picked fields, so the UPI ID and check-in code can never leak.
- Spam guards: honeypot (pretends success), 3 per phone per gym and 10 per IP per gym-day, counted in the database (the per-IP limit replaced a 50-per-gym cap after testing).
- 74 backend tests pass (3 new).

### 28. PRD-007 web: public gym page, trial form, trial requests, add as member (2026-12-29)
- Built the screens above; moved two timing helpers into `gym/openingHours.ts` so the member home, "my shifts" and the public page share them; fixed `api()` for empty bodies.
- Build and lint clean; 22 web tests pass (5 new: `openNow`/`dayKeyOf`/`hoursText`, `readBody`, `trialMessage`).
- Browser check with a throwaway gym: public page at 375px and 1280px (no sideways scroll), form errors, success message; owner list with two requests, "add as member" prefilled, saved, and the request marked JOINED; dashboard "1 new trial request". Test data deleted.

### 29. Testing pass and review fixes (2026-12-29)
- About 100 end-to-end checks against the running API: all real behaviour correct (the 6 misses were wrong guesses in the script about status codes).
- Fixed: check-in after an early renewal, OTP tries under parallel guesses, double-tap locks for payments and PT sessions, cache cleared on sign-in, stricter owner check, fees refreshed after removing a plan.
- 78 backend tests (4 new, each shown failing before its fix), 22 web tests.

### 30. Per-IP limits for OTP codes and trial requests (2026-12-29)
- On the user's "Yes, add them": V9 `request_ip` columns + indexes; OTP limits per number per IP, plus 15/number and 20/IP caps; any open code works at verify; trials limited to 10 per IP per day instead of 50 per gym; `server.forward-headers-strategy: native`.
- 80 backend tests pass (3 new).

### 31. UI polish from a better-ui review (2026-12-30)
- Kept Tailwind and the house design system; Material UI and Bootstrap were not added (they would fight the dark + lime look, duplicate `components/`, and add weight to phone pages).
- Pill links (call, WhatsApp) and filter chips got `border border-transparent` under their shadow ring, so Windows high-contrast mode (which removes shadows) still draws their edge.
- "more" page icons: 2px stroke to match their medium-weight labels.
- `index.css`: links and buttons drop the grey tap flash on phones (`-webkit-tap-highlight-color: transparent`), since each draws its own hover/active look.
- Form cards that hold inputs use outer corner = input corner (8px) + padding: `rounded-xl` (24px) with `p-4`, `rounded-[28px]` with `p-5` (invite trainer, sell PT, record payment, trial form).

### 32. PRD-009: light and dark theme switch (2026-12-30)
- Master colour table in THEME.md (dark + light + measured contrast); light overrides in `index.css`; `accent` and `shadow-fr` tokens; 18 lime-as-text classes moved to `accent`; 15 lime fills got the light-only ring; the 9 hard-coded dark pickers are gone.
- `lib/theme.ts` (+ 4 tests), the inline early script, `ThemeSwitch` on the more and member pages.
- Build and lint clean; 26 web tests pass. Browser: dashboard, members, a member page, fees, more, the member page and the public page in light at 1280px and 375px; dark unchanged; the choice survives a reload; "system" follows the device.

### 33. PRD-010: brand and personal colours (2026-12-30)
- Light default → black + lime. V10 colour columns with CHECK constraints on `gyms`, `staff`, `members`. `Colours` embeddable record; 3 PUT endpoints; colours on the existing responses.
- `lib/colours.ts` (+ 8 tests over 18 colours, both themes), `useBrandColours`, `ColourSettings` in 3 places.
- 84 backend tests (4 new), 34 web tests. Browser: light default, gym red + blue accent across the app and the public page, personal teal override in light and dark, "use gym colours", 375px.

### 34. Button text in the accent colour (PRD-010 Q10, 2026-12-30)
- `lib/colours.accentOn(accent, fill)`: the accent, shaded lighter or darker (same hue) until it reads at 4.5:1 on that exact button fill. If no shade of it can, it uses black or white. `cssVars` uses it for the text on buttons when an accent is set; without an accent it's still black/white, and spotr's default pairs are untouched.
- Tested on all 324 main × accent pairs in both themes. The picker labels now say what the code does: main = buttons, selected tabs and chips, switches, tags; accent = text on buttons, links, active menu item, highlights.

### 35. Picker hint and one-tap fix (PRD-010 Q11, 2026-12-30)
- Why it was needed: white on pure red (#ff0000) is only 4.0:1, so the readability rule swapped the button text to dark. That was correct, but invisible, so it looked broken.
- `lib/colours.fillFor(accent, main)` tries the main colour a little darker and a little lighter, 1% lightness at a time, and returns the first shade on which the accent reads at 4.5:1 exactly as picked (null if none can).
- `ColourSettings` → `ButtonTextHint`: shown only when the button text differs from the picked accent. It names the three colours with little swatches and offers "use #eb0000 for buttons".

### 36. PRD-009 and PRD-010 marked Done (2026-12-30)
- Confirmed by the user and pushed on `feat/prd-009-010-theme-colours`.

### 37. Layout: use the width (better-layout, 2026-12-30)
- Installed the `better-layout` skill (`npx skills add https://github.com/jakubkrehel/skills --skill better-layout`, global, for Claude Code). Its install-time security checks passed: Safe, 0 alerts, Low.
- **Why:** most owner pages capped themselves at 672px or 768px and sat on the left, leaving 35–40% of a laptop screen empty, although THEME.md already allowed 80rem.
- **What changed** (rules now in THEME.md §4):
  - **Dashboard:** one grid of six cards. Phones and tablets keep 3 + 1 + 2; from 1280px it's two rows of three, so "checked in today" no longer takes a row of its own.
  - **A member's page:** from 1280px, two columns at 2:1. The plan, older plans and PT are on the left; details and actions on the right. The name and the visits strip stay on top. Below 1280px it's one column in the same order (DOM order = reading order).
  - **Gym settings:** from 1280px the details form is on the left and the brand colours on the right, staying in view (`sticky`) while the form scrolls. The page went from 2,320px to 1,805px tall.
  - **Card grids** fit as many per row as the width allows and only collapse when a card would get too narrow:
    - plans (each plan is now its own card, at least 18rem);
    - trial requests (at least 24rem);
    - trainers (at least 34rem, so the shift editor still fits inside a card);
    - the more page's links (at least 18rem).

    They use `repeat(auto-fill, minmax(min(100%, …), 1fr))`: `min(100%, …)` stops a card being wider than a 320px phone.
  - **Fees and check-ins** use the full width; their amounts stay at the right edge of each row.
  - **Forms** stay narrow (unchanged). The more page's appearance and colour settings keep a form width.
- **Checked in the browser:**
  - every changed page uses the full content width at 1440px (1,120px) and 1280px (960px);
  - none scrolls sideways at 1440, 1280, 1024, 375 or 320px;
  - phones look as before;
  - the shift editor fits in a half-width trainer card;
  - the colours column stays in view;
  - light and dark both checked.
- Build, lint and 38 web tests pass.
