# spotr

"your gym, spotted." A website that runs independent Indian gyms (one owner, 50–500 members). **Gym owners pay; members use it free.**
India-first: INR, UPI, Asia/Kolkata. Gen Z minimal brand, dark + lime.
`spotr-api/` = Spring Boot 4 · Java 21 · SQL Server 2022 · Flyway. `spotr-web/` = React 19 · TypeScript · Vite · Tailwind 4 · TanStack Query.

## Docs map: what each file is for

| File | Role |
|---|---|
| [docs/TASKS.md](docs/TASKS.md) | Register of all PRDs and their status. The only source of what to build. |
| `docs/prd/PRD-XXX-*.md` | One PRD each: requirements **plus its grill Q&A**, build plan and build notes. |
| [docs/prd/_TEMPLATE.md](docs/prd/_TEMPLATE.md) | Template for a new PRD. |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | How to write code: backend, frontend, tenancy, money, dates, API rules. |
| [docs/THEME.md](docs/THEME.md) | How it looks and sounds: colours, fonts, spacing, icons, motion, copy. |
| [docs/SYSTEM_DESIGN.md](docs/SYSTEM_DESIGN.md) | Registry of everything that exists: routes, pages, components, hooks, helpers, endpoints, services, repositories, entities, tables, migrations, stored procedures. **Reuse before you create.** |
| [docs/EXPLAIN.md](docs/EXPLAIN.md) | Beginner-friendly explanation of every part of the code and a build log of every step, with the *why*. |
| `spotr-api/CLAUDE.md`, `spotr-web/CLAUDE.md` | Commands and quick rules for each side. |

## The development gate (follow it in this order, every time)

**No code is written for a feature until every step below is done.**

1. **Read the PRD in full**, `docs/prd/PRD-XXX-*.md`: every section **and every question and answer in its Grill log**. Grill answers override the earlier sections wherever they disagree. If the PRD has open questions or isn't `Ready`, stop and say so.
2. **Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)** and apply its backend and frontend rules.
3. **Read [docs/THEME.md](docs/THEME.md)** for any work that touches the UI.
4. **Read [docs/SYSTEM_DESIGN.md](docs/SYSTEM_DESIGN.md)** and search the code for anything the PRD needs that already exists (components, hooks, helpers, endpoints, services, repositories, tables, stored procedures). **Use or extend what exists; never create a duplicate.** The build plan names what it reuses and what is genuinely new, and the new items are added to SYSTEM_DESIGN.md as `planned`.
5. **Don't implement. Ask.** Write the Build plan into the PRD (section 10: steps, each with how it will be verified, plus what will be skipped) and show it to the user. **Wait for an explicit yes.** Then set the status to `Approved` and record the date. Silence, "looks good" about a different question, or an earlier approval for another PRD is not a yes.
6. Build exactly the approved plan. If something in the plan turns out wrong or a new decision is needed, **stop and ask** instead of improvising. **While coding, keep two files up to date in the same change, step by step, not at the end:**
   - [docs/EXPLAIN.md](docs/EXPLAIN.md): add each new file or function to the file-by-file sections and a Build log entry, in plain language a beginner understands: what it does, and why it's written that way. **The backend is the focus (the user is learning it):** every function's logic step by step, every database query (show the SQL that a repository method or JPQL query runs, and why it's written that way), every table, index and stored procedure, which file each piece of logic lives in and why it lives there, plus API examples. UI code gets a short description only.
   - [docs/SYSTEM_DESIGN.md](docs/SYSTEM_DESIGN.md): add, change or deprecate the rows for every route, component, hook, helper, endpoint, service, repository, entity, DTO, table, index, migration and stored procedure the change touches; flip `planned` to `live` once verified.
7. Verify (build, tests, lint, browser check for UI) and check that EXPLAIN.md and SYSTEM_DESIGN.md match the code. Then write Build notes (section 11) and set the status to `Done` only after the user confirms.

Small fixes the user asks for directly in chat (a typo, a one-line change) don't need a PRD, but still follow ARCHITECTURE.md and THEME.md, still ask before editing, and still update EXPLAIN.md and SYSTEM_DESIGN.md when the fix changes code.

## Grilling a PRD

When the user says **"grill PRD-XXX"**:
1. Read the PRD, set its status to `Grilling` (in the PRD and in TASKS.md).
2. Run the `grilling` skill on it: **one question per message** (the user's preference), numbered, each with a recommended answer.
3. Record every question and the user's answer **in the user's words** in the PRD's Grill log, with which section it changed. Update those sections so the PRD body matches the answers. Ambiguous answers get a follow-up question, never a guess.
4. When no open questions remain, set the status to `Ready` in both files.

Claude never answers grill questions on the user's behalf, **unless the user delegates** (as on 2026-12-29: "take all the decisions… I will review it"). Then Claude decides each question using ARCHITECTURE.md, THEME.md and the karpathy-guidelines, ponytail and ui-ux-pro-max rules, records each answer as **"Claude's decision (delegated)"** with the reason, and marks the PRD `Ready` only after the user has reviewed the decisions and said so. Anything Claude is genuinely torn on is still asked.

**Non-stop delegation (2026-12-29, PRD-003 → PRD-007).** The user said: "build till prd 007 non stop but keep doig the entries and keep track of every decsion u make and why was that made also maintain the explain file for each change for each step". For these PRDs only, Claude drafts the PRD, decides every grill question, writes the build plan, records it as approved under this delegation (quoting it), builds, verifies, and writes build notes, without stopping for review or a yes. Every decision is logged in the PRD with its reason, plus new dependencies, which ARCHITECTURE.md otherwise needs a separate OK for. Each PRD ends at **"Built, waiting for user review"**; it becomes `Done` only when the user confirms. Everything else (branches, no commits unless asked, EXPLAIN.md and SYSTEM_DESIGN.md kept current step by step) still applies.

## Working rules

- Work on a branch, never directly on `main`. Commit only when the user asks.
- Keep `docs/TASKS.md` status in step with each PRD file.
- If a change would alter ARCHITECTURE.md or THEME.md, propose the doc change first and update it once the user agrees.
- Report honestly: what ran, what passed, what couldn't be verified.

## Commands

```
(SQL Server runs as a Windows service; see docs/ARCHITECTURE.md §4 Database)
cd spotr-api && ./mvnw spring-boot:run        # API on :8080
cd spotr-api && ./mvnw test                   # needs local SQL Server + spotr-api/.env.local
cd spotr-web && npm run dev                   # web on :5173, proxies /api to :8080
cd spotr-web && npm run build && npm run lint
```
