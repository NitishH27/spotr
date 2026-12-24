# spotr

your gym, spotted.

A website that runs independent Indian gyms: members, plans, fees and renewals (UPI), attendance, trainers, and new-member trials. Gym owners pay; members use it free.

| Folder | What |
|---|---|
| `spotr-api` | Spring Boot 4 / Java 21 backend (SQL Server 2022, Flyway, Spring Security) |
| `spotr-web` | React 19 + TypeScript + Vite frontend (Tailwind 4, TanStack Query, React Router) |
| `docs` | Architecture rules, theme, task register and PRDs |

## Prerequisites
JDK 21, Node 20+, SQL Server 2022 (Developer or Express) with TCP/IP enabled on port 1433, a `spotr` database and a `spotr` SQL login (db_owner of `spotr`).
Put the login's password and a token-signing secret in `spotr-api/.env.local` (git-ignored):
```
DB_USER=spotr
DB_PASSWORD=<password>
JWT_SECRET=<32+ random bytes, base64>
```
Generate the secret in PowerShell with `[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))`. The API won't start without it.

## Run locally
```
cd spotr-api && ./mvnw spring-boot:run        # API on http://localhost:8080
cd spotr-web && npm install && npm run dev    # web on http://localhost:5173
```
