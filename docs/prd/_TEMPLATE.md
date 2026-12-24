# PRD-XXX: <title>

| | |
|---|---|
| **Status** | Draft |
| **Area** | api / web / both |
| **Created** | YYYY-MM-DD |
| **Depends on** | PRD-… or none |

## 1. Problem
What's wrong or missing, and for whom (owner, trainer, member, visitor). One short paragraph.

## 2. Goal
What is true when this is done, in the user's words.

## 3. Scope
**In:**
- …

**Out (not in this PRD):**
- …

## 4. User stories
- As a …, I want …, so that …

## 5. Requirements
Numbered, so grill answers and tests can point at them.
1. …

## 6. Acceptance criteria
Checkable statements. Each becomes a test or a manual check. Include a tenancy check (gym A can't see gym B) for every new endpoint.
- [ ] …

## 7. UI notes
Screens, states (empty, loading, error, success), copy. Which area: owner dashboard `/app`, member `/me`, public `/g`. Follows [THEME.md](../THEME.md).

## 8. API and data notes
Endpoints, request and response shapes, new tables or columns. Follows [ARCHITECTURE.md](../ARCHITECTURE.md).

---

## 9. Grill log

Filled in when the user says **"grill PRD-XXX"**. Claude asks with the `grilling` skill; every question and the user's answer (in the user's words) is recorded here. When an answer changes sections 3–8, those sections are updated too and the "Changed" column says where.

| # | Question | Answer (user's words) | Changed |
|---|---|---|---|

**Open questions:** —

---

## 10. Build plan

Written by Claude **after** reading this whole PRD, ARCHITECTURE.md, THEME.md and SYSTEM_DESIGN.md, and shown to the user for approval. No code before the user approves.

**Reuses (already in SYSTEM_DESIGN.md):** …
**New (added to SYSTEM_DESIGN.md as `planned`):** …

1. … → verify: …

Every step also updates EXPLAIN.md (beginner explanation + build log) and SYSTEM_DESIGN.md (registry rows) as it goes.

**Approved by user on:** —

## 11. Build notes

What was built, what was skipped and why, what couldn't be verified.
