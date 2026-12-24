# spotr-api

Spring Boot 4.2 · Java 21 · package `com.spotr`. Full rules: [../docs/ARCHITECTURE.md](../docs/ARCHITECTURE.md) §3–§6. The development gate in [../CLAUDE.md](../CLAUDE.md) applies.

## Commands
```
./mvnw -DskipTests package       # compile + jar
./mvnw test                      # needs the local SQL Server and .env.local
./mvnw spring-boot:run           # API on :8080
```
JDK 21 is at `C:\Program Files\Eclipse Adoptium\jdk-21.*`. If `java` isn't on PATH in a shell, set `JAVA_HOME` to it.
If the app fails with "Unable to establish loopback connection" inside a sandbox, add `-Djdk.net.unixdomain.tmpdir=target`.

## Quick rules
- Package by feature (`auth`, `gym`, `member`, `plan`, `payment`, `attendance`, `staff`, `lead`): Controller → Service → Repository. No interface for a single-implementation service.
- **Every gym-owned table has `gym_id`; every query filters by the caller's gym.** Another gym's data returns 404.
- DTOs are records; entities never leave the service layer.
- Schema changes only through a new Flyway file `V{n}__*.sql`. Never edit one that has run.
- Money is `long` paise. Membership dates are `LocalDate` in Asia/Kolkata. Timestamps are `Instant` (UTC).
- `@Valid` on every request body; errors as `ProblemDetail`.
