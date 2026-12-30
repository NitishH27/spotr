# spotr tasks

Every piece of work is a PRD. This file is the register: one row per PRD. The PRD itself lives in `docs/prd/PRD-XXX-short-name.md`, and its grill questions and answers are stored **inside that same file**.

## Status flow

```
Draft  →  Grilling  →  Ready  →  Approved  →  In progress  →  Done
                                                    ↘ Blocked
```

| Status | Meaning | Who moves it |
|---|---|---|
| **Draft** | Listed, or written but not yet grilled | user or Claude, on request |
| **Grilling** | Grill session running; Q&A being recorded | Claude, when the user says "grill PRD-XXX" |
| **Ready** | All grill questions answered, no open questions | Claude, once every question has an answer |
| **Approved** | User said yes to Claude's build plan | **user only** |
| **In progress** | Being built | Claude |
| **Done** | Built, checks pass, user accepted | Claude, after the user confirms |
| **Blocked** | Waiting on a decision or dependency (say which) | either |

**Claude never builds a PRD that isn't `Approved`.** See the gate in [CLAUDE.md](../CLAUDE.md).

## How to add a PRD

1. Take the next number. Numbers are never reused.
2. Copy [prd/_TEMPLATE.md](prd/_TEMPLATE.md) to `prd/PRD-XXX-short-name.md` and fill in the top sections.
3. Add a row below with status **Draft**.

## Register

| ID | Title | Status | Area | Depends on | File |
|---|---|---|---|---|---|
| PRD-001 | Owner sign-up and gym setup | Done (2026-12-24) | api + web | — | [PRD-001](prd/PRD-001-owner-auth-gym-setup.md) |
| PRD-002 | Plans and members | Done (2026-12-29) | api + web | 001 | [PRD-002](prd/PRD-002-plans-members.md) |
| PRD-003 | Fees and renewals | Built, waiting for user review | api + web | 002 | [PRD-003](prd/PRD-003-fees-renewals.md) |
| PRD-004 | Member login and member page | Built, waiting for user review | api + web | 002, 003 | [PRD-004](prd/PRD-004-member-login.md) |
| PRD-005 | Attendance | Built, waiting for user review | api + web | 004 | [PRD-005](prd/PRD-005-attendance.md) |
| PRD-006 | Trainers | Built, waiting for user review | api + web | 001, 002 | [PRD-006](prd/PRD-006-trainers.md) |
| PRD-007 | Public gym page and trials | Built, waiting for user review | api + web | 001, 002 | [PRD-007](prd/PRD-007-public-page-trials.md) |
| PRD-008 | Forgot password | Draft (outline) | api + web | 001 | — |
| PRD-009 | Light and dark theme switch | Built, waiting for user review | web | — | [PRD-009](prd/PRD-009-light-dark-theme.md) |
| PRD-010 | Choosable brand colours | Built, waiting for user review | api + web | 009 | [PRD-010](prd/PRD-010-brand-colours.md) |

### Outlines (become full PRDs when we get to them)
- **PRD-002 Plans and members:** membership plans (name, duration in days or months, price); add, edit, archive and search members by name or phone; computed status (active / expiring / expired).
- **PRD-003 Fees and renewals:** record payments (UPI or cash, partial allowed), UPI pay link and QR per due fee, expiry dashboard, renewal reminders through WhatsApp click-to-chat links.
- **PRD-004 Member login and member page:** phone + OTP (SMS provider and DLT registration to decide), member's plan, days left, "renew now" UPI link, payment history.
- **PRD-005 Attendance:** gym QR poster; member scans it from their page to check in; today's check-ins; members inactive for X days.
- **PRD-006 Trainers:** staff accounts with roles, trainer schedules, personal-training packages and sessions.
- **PRD-007 Public gym page and trials:** `/g/<gym-slug>` with plans and timings (photos later); free-trial request form; leads list for the owner.
- **PRD-008 Forgot password:** owner/staff password reset by email.
- **PRD-009 Light and dark theme switch:** system / light / dark, master colour table in THEME.md.
- **PRD-010 Choosable brand colours:** pick the main colour (fixes lime blending in light mode).

### Later (not yet PRDs)
Rate limiting (needs a store: Redis was dropped because Docker can't run here; decide when it's a PRD), terms and privacy pages, production database hosting, multi-branch chains, studios (yoga, CrossFit…), payment gateway, workout and diet plans, sign out everywhere.
