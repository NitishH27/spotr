# PRD-003: Fees and renewals

| | |
|---|---|
| **Status** | Built, waiting for user review (non-stop delegation, see §9) |
| **Area** | both (api + web) |
| **Created** | 2026-12-29 |
| **Depends on** | PRD-002 |

## 1. Problem
Members are on plans, but spotr doesn't know who has paid. Owners chase fees from memory, collect UPI to their own phone and cash at the desk, and have no single place that says "who owes what" or "how much came in this month". Renewals slip because nobody reminds members before their plan ends.

## 2. Goal
Every membership shows what's due, what's paid and what's left. The owner records UPI or cash payments (partial allowed), shows a UPI QR or sends a UPI-ready WhatsApp reminder, sees dues and this month's collection in one place, and renews members in one step (new plan + payment together).

## 3. Scope
**In:**
- Payments against a membership: UPI or cash, partial allowed, date, note; void (not delete) a wrong payment
- Joining fee and discount on a membership, set when the plan starts
- Balance per membership (computed, never stored): due = price + joining fee − discount; balance = due − paid
- Record a payment together with starting a plan (add member, start a plan / renew)
- UPI pay link and QR for the balance (needs the gym's UPI ID)
- WhatsApp reminder links: "fee due" and "plan ending" messages
- Fees screen (nav "fees" enabled): **due**, **collected** (per month, UPI vs cash), **renewals** (expiring + expired)
- Dashboard: "₹… collected this month", "₹… due"
- Removing a membership that has payments is blocked

**Out:**
- Payment gateway, automatic UPI confirmation (ARCHITECTURE.md §5: spotr never claims a UPI payment succeeded)
- Refunds, GST invoices, printed receipts, export to Excel
- Automatic/scheduled reminders, WhatsApp Business API, SMS (ARCHITECTURE.md §6)
- Logging which reminders were sent (Q15)
- Editing joining fee/discount after the plan starts (Q6)

## 4. User stories
- As an owner, I want to record "₹600 cash today" in two taps, so that dues stay correct.
- As an owner, I want to show a QR at the desk, so that the member pays the exact balance by UPI.
- As an owner, I want one list of who owes money, so that I stop chasing from memory.
- As an owner, I want to send a polite WhatsApp reminder with the amount and my UPI ID, so that members pay without a call.
- As an owner, I want to see this month's collection split by UPI and cash, so that I can match it with my bank and cash box.

## 5. Requirements
### Money on a membership
1. A membership gains `joiningFeeMinor` (≥ 0, default 0) and `discountMinor` (≥ 0, default 0), set when it's created. `discount ≤ price + joining fee` (Q5, Q6).
2. `dueMinor = price + joiningFee − discount`; `paidMinor` = sum of its **non-voided** payments; `balanceMinor = due − paid`. Payment status: `PAID` (balance 0, includes ₹0 plans), `PARTLY_PAID` (0 < paid < due), `UNPAID` (paid 0, due > 0) (Q3, Q12). Never stored.
### Payments
3. A payment: `amountMinor` (≥ ₹1, ≤ the membership's balance: no overpayment, Q4), `method` `UPI` | `CASH` (Q7), `paidOn` (date; default today; not in the future; past allowed, Q8), optional `note` (≤ 200), recorded by staff.
4. Wrong payments are **voided**, never deleted: `voidedAt`, `voidedBy`, `voidReason` (required, ≤ 200). Voided payments stay visible (struck through) and don't count (Q9).
5. `POST /members` (with a membership) and `POST /members/{id}/memberships` accept optional `joiningFeeMinor`, `discountMinor` and `payment { amountMinor, method, paidOn? }`; the membership and payment are saved together (Q10).
6. A membership with **any** payment, voided or not, can't be removed (`409 "this plan has payments, so it can't be removed"`) (Q11).
### UPI and reminders
7. UPI link (Q13): `upi://pay?pa=<gym UPI ID>&pn=<gym name>&am=<balance, 2 decimals>&cu=INR&tn=<plan name, ≤ 40 chars>`, each value URL-encoded. Shown as a QR and a tappable link. Without a gym UPI ID: "add your UPI ID in settings to show a QR" with a link.
8. WhatsApp reminders (Q14) open `https://wa.me/91XXXXXXXXXX?text=<message>`. Messages (lowercase voice, never shaming, THEME.md §10):
   - fee due: "hi asha, ₹600 is due for your monthly plan at iron house. you can pay by UPI to irongym@okaxis or at the desk. thank you!"
   - plan ending: "hi asha, your monthly plan at iron house ends on 14 feb. renew at the desk or pay ₹1,200 by UPI to irongym@okaxis to keep going 💪" (without UPI ID: "renew at the desk to keep going")
   - expired: "hi asha, your monthly plan at iron house ended on 14 feb. we'd love to see you back — renew at the desk or pay ₹1,200 by UPI to irongym@okaxis."
### Fees screen and dashboard
9. **Due** (Q16): every membership with balance > 0 (non-archived members), oldest start first: member, plan, dates, due/paid/balance, "remind" and "record payment".
10. **Collected** (Q17): a month picker (default this month, gym timezone); total, UPI total, cash total; the month's payments newest first (voided shown struck through, not counted).
11. **Renewals** (Q18): reuses the member list (`EXPIRING`, then `EXPIRED`, sorted by end date) with "remind" and "renew" (= start a plan with the same plan preselected, PRD-002).
12. Dashboard (Q19): "₹… collected this month" and "₹… due" cards next to the member counts.
13. Every endpoint gym-scoped; owner only (PRD-006 decides trainers).

## 6. Acceptance criteria
- [ ] Start a plan with joining fee ₹500 and discount ₹200 on a ₹1,200 plan → due ₹1,500; record ₹1,000 cash → balance ₹500, PARTLY_PAID; record ₹500 UPI → PAID.
- [ ] Payment > balance → `400`; payment ₹0 → `400`; future date → `400`; discount > price + fee → `400`.
- [ ] Void a payment → balance goes back up; voiding needs a reason; voiding twice → `409`.
- [ ] Add member with plan + payment in one request; renew (start a plan) with payment.
- [ ] Remove a membership with payments (even only voided ones) → `409`; one without payments → allowed.
- [ ] Dues list = memberships with balance > 0 only; archived members excluded; ₹0 plan never due.
- [ ] Month summary: totals by method match the payments listed; voided excluded; payment on 31st 11:59 pm IST counts in that month (dates are local dates).
- [ ] UPI link built exactly as §5.7 (unit-tested: amount "600.00", encoding of spaces and "&"); WhatsApp text matches §5.8 (unit-tested).
- [ ] Tenancy: gym B can't pay, void, list or summarize gym A's money (`404` / empty).
- [ ] Browser at 375px and 1280px: record payment, QR, remind link, fees tabs, dashboard money cards.

## 7. UI notes
- **Member page:** each membership shows "due ₹1,500 · paid ₹1,000 · **₹500 left**" (or "paid ✓"). Latest unpaid → "record payment" (amount defaults to the balance, method UPI/cash toggle, date default today, note) and "show UPI QR" (QR + link + "they pay, then you tap record payment"). Payment list under each membership with "void" (asks for a reason).
- **Remind button** (member page, due list, renewals): opens WhatsApp with the right message (`target="_blank"`).
- **Start a plan / add member:** under the plan: "joining fee" and "discount" (₹, optional, collapsed "add fee or discount"), the preview line shows the total due, then "payment now": amount (default = total due), UPI / cash, or "not paid yet".
- **Fees screen `/app/fees`:** tabs due · collected · renewals (`aria-pressed` buttons, state in the URL `?tab=`). Due rows: member, plan, "₹500 left", remind, record (opens the member page payment form). Collected: month select ("dec 2026"), three totals (total / UPI / cash), payments list. Renewals: expiring first, then expired.
- **Dashboard:** two money cards: "₹18,400 collected in dec" and "₹4,500 due" (links to the fees tabs).
- All money through `lib/money.ts`, `tabular-nums`.

## 8. API and data notes
**Migration `V4__payments.sql`**
- `memberships` + `joining_fee_minor BIGINT NOT NULL DEFAULT 0`, `discount_minor BIGINT NOT NULL DEFAULT 0`, check `joining_fee_minor >= 0 AND discount_minor >= 0 AND discount_minor <= price_minor + joining_fee_minor`.
- `payments`: `id`, `gym_id → gyms`, `membership_id → memberships`, `member_id → members` (Q23), `amount_minor BIGINT` check `> 0`, `method NVARCHAR(10)` check (`UPI`,`CASH`), `paid_on DATE`, `note NVARCHAR(200) NULL`, `recorded_by → staff`, `created_at`, `voided_at DATETIMEOFFSET NULL`, `voided_by → staff NULL`, `void_reason NVARCHAR(200) NULL`, check "voided ⇔ reason and voider present". Indexes `ix_payments_gym_membership (gym_id, membership_id)`, `ix_payments_gym_paid_on (gym_id, paid_on)`.

**Endpoints** (all `/api/app`, owner token)
| Method | Path | Body | Success |
|---|---|---|---|
| POST | `/members` and `/members/{id}/memberships` | + `joiningFeeMinor?`, `discountMinor?`, `payment?: { amountMinor, method, paidOn? }` (inside `membership` for `/members`) | `201` MemberDetail |
| POST | `/members/{id}/memberships/{mid}/payments` | `{ amountMinor, method, paidOn?, note? }` | `201` MemberDetail |
| POST | `/payments/{pid}/void` | `{ reason }` | `200` MemberDetail |
| GET | `/fees/dues?page=` | — | `{ items: [DueRow], total, page, pageSize }` |
| GET | `/fees/summary?month=YYYY-MM` | — | `{ month, collectedMinor, upiMinor, cashMinor, dueMinor, dueCount }` |
| GET | `/fees/payments?month=YYYY-MM` | — | `[PaymentRow]` (member name, plan, amount, method, paidOn, voided) |

`MemberDetail.memberships[]` gains `joiningFeeMinor`, `discountMinor`, `dueMinor`, `paidMinor`, `balanceMinor`, `paymentStatus`, `payments[]`.

---

## 9. Decision log (non-stop delegation)
The user delegated all decisions on 2026-12-29: "build till prd 007 non stop but keep doig the entries and keep track of every decsion u make and why was that made also maintain the explain file for each change for each step" (with karpathy-guidelines, ponytail, ui-ux-pro-max, better-ui). Every decision below is **Claude's**, with its reason; the user reviews them afterwards.

| # | Question | Decision | Why |
|---|---|---|---|
| Q1 | What do payments attach to? | A **membership** (not a member "wallet") | ARCHITECTURE.md defines a payment as money for a membership; one membership = one bill keeps "what's left" obvious |
| Q2 | Partial payments? | Yes, any number until the balance is 0 | Outline + common practice (pay half now, half on the 15th) |
| Q3 | Store the balance? | No: computed from price, fee, discount and payments | ARCHITECTURE.md §5: never store a balance that can be computed; it can't drift |
| Q4 | Overpayment / advance credit? | Refused (`amount ≤ balance`) | Credits need a wallet and carry-forward rules nobody asked for (ponytail); renewals can be paid on the new membership |
| Q5 | Joining (admission) fee? | A per-membership `joiningFeeMinor`, entered when the plan starts | PRD-002 pushed fees here; many Indian gyms charge it once; a field on the bill is simpler than a fee catalogue |
| Q6 | Discounts? | Per-membership `discountMinor` (₹, not %), set when the plan starts; not editable later | ARCHITECTURE.md's balance formula includes discounts; editing after payments complicates history. A wrong one is fixed by voiding + removing + re-adding |
| Q7 | Payment methods? | `UPI`, `CASH` only | ARCHITECTURE.md §5; others need a PRD |
| Q8 | Payment date rules? | Default today; past allowed; future refused | Owners record yesterday's cash today; a future payment is always a typo |
| Q9 | Fix a wrong payment? | **Void** with a reason, keep the row | Money records must be auditable (karpathy: never cut what prevents data loss); deleting hides mistakes |
| Q10 | Record payment while starting a plan? | Yes, optional `payment` in the same request, saved in one transaction | The front-desk moment is "renew and pay"; one step, no half-saved state |
| Q11 | Remove a membership that has payments? | Blocked whenever it has any payment, voided or not (revised while building: the first draft said "until voided") | Voided payments are kept for the audit trail (Q9) and still point at the membership; allowing removal would mean deleting money history. A wrong plan with payments is left as history, and the right one is started after it |
| Q12 | ₹0 plans? | Always `PAID`, never in dues | Staff/free plans owe nothing |
| Q13 | UPI link and QR? | Standard `upi://pay` link for the **balance**; QR drawn in the browser with the `qrcode` package (new dev-free runtime dependency, ~30 kB) | ARCHITECTURE.md §5 format; a QR at the desk is the fastest way to pay; writing a QR encoder by hand is error-prone (ponytail: installed/standard library beats custom code) |
| Q14 | Reminder channel and wording? | WhatsApp click-to-chat with three templates (due, ending, expired) | ARCHITECTURE.md §6; templates follow THEME.md §10 voice (friendly, never shaming) |
| Q15 | Log sent reminders? | No | spotr can't know if the owner pressed send in WhatsApp; a log would be guesses (karpathy: no speculative features) |
| Q16 | Dues list order? | Oldest start date first | Oldest debts are the ones most likely to be forgotten |
| Q17 | Collection report? | Per calendar month in the gym's timezone, split UPI / cash, voided excluded | Owners reconcile the bank (UPI) and the cash box separately |
| Q18 | Renewals view? | Reuse the PRD-002 member list (expiring, then expired) with remind + renew | Reuse before create (SYSTEM_DESIGN.md); the status SQL already exists |
| Q19 | Dashboard money? | "collected this month" + "due" cards linking to the fees tabs | The two numbers an owner checks daily |
| Q20 | Default payment in add-member / renew form? | Amount = total due, method UPI; "not paid yet" is one tap | Most members pay when they join/renew; defaulting to the full amount saves typing. Explicit "not paid yet" avoids silent unpaid records when moving members over |
| Q21 | Dues SQL approach? | Native SQL with `OUTER APPLY (SELECT SUM … WHERE voided_at IS NULL)` per membership, like PRD-002's status query | Same pattern the user already learned; computes balance in the database so paging/sorting work |
| Q22 | Who can record/void? | Owner only (until PRD-006) | Same as PRD-002 Q18 |
| Q23 | Store `member_id` on payments too? | Yes (a copy of the membership's member) | Voiding a payment must return the member page, and the month list shows member names: both would otherwise need a lookup through the membership every time. The membership never changes owner, so the copy can't go stale |

| Q24 | Reminder greeting: lowercase names like the PRD example ("hi asha")? | No: the first name **as typed** ("hi Asha") | spotr's lowercase voice is for its own words; a person's name is theirs and shouldn't be changed |
| Q25 | Where does the QR come from? | Drawn in the browser (`components/UpiQr`) | No server work or image storage; the link is already built on the web for the WhatsApp text |

**Open questions:** none.

---

## 10. Build plan
Written 2026-12-29. **Approved under the non-stop delegation** (quote in §9), not by an explicit per-plan yes.

**Reuses:** `MemberService.addMembership` (+ fee/discount/payment), `MembershipDates`, `MemberRepository.CURRENT` status SQL (renewals), `TimeConfig.gymToday`, `JwtService.requireOwner/requireGymId`, `ApiException`, `TestAccounts`, `lib/money.ts`, `lib/dates.ts`, `MembershipFields`, `StatusBadge`, `MembersPage` list hooks (`useMembers`), `DashboardHome`, `NavItems`.
**New:** V4 migration; `payment/` (`Payment`, `PaymentMethod`, `PaymentRepository`, `PaymentService`, `PaymentController`, `FeeController`, `PaymentDtos`); web `lib/upi.ts`, `lib/whatsapp.ts` (+ tests), `features/fees/` (`api.ts`, `FeesPage`), `features/members/PaymentPanel` (record payment, QR, payments list, void), `components/UpiQr`; dependency `qrcode`.

1. V4 migration → verify: tests apply it; `sqlcmd` lists `payments` and new columns.
2. Membership money fields + payment entity/repository/service (record, void, balance rules, block removal) → verify: integration tests for every §6 money criterion and tenancy.
3. Fees endpoints (dues SQL, month summary, month payments) → verify: tests for dues membership/archived/₹0, month boundaries, voided excluded, tenancy.
4. Web `lib/upi.ts`, `lib/whatsapp.ts` + tests → verify: `npm test`.
5. Member page payments (record, QR, void, remind), add/renew form fee/discount/payment, fees screen, dashboard cards, nav → verify: build, lint, browser at 375px/1280px.
6. EXPLAIN.md (backend in depth) and SYSTEM_DESIGN.md at every step; build notes.

**Skipped:** everything in §3 Out.

## 11. Build notes
Built 2026-12-29 on branch `feat/prd-002-plans-members` (PRD-002 and PRD-003 share it; nothing committed yet).

**Checks run**
- `./mvnw test`: **55 tests, 0 failures** (new: `PaymentRulesTest` 4, `PaymentFlowTest` 4 covering every §6 money criterion and tenancy).
- `npm test`: **14 tests** (new `links.test.ts`: UPI amount/encoding, WhatsApp link and all three messages). `npm run build` and `npm run lint` pass.
- Browser at 1280px (fees: due, collected) and 375px (member page money line, record payment button, reminder link) with a throwaway gym, deleted afterwards. The QR library call was checked in the browser with a real UPI link (see EXPLAIN.md build log 20 for why the on-page QR showed the no-UPI fallback during the check).

**Changes while building (all logged in §9):** Q11 revised (a plan with any payment, even voided, can't be removed); Q23 (`member_id` on payments); Q24 (names as typed); Q25 (QR in the browser); `Money.rupees` hand-writes Indian grouping because Java's `NumberFormat` can't (caught by a test).

**Not verified in the browser:** recording and voiding a payment through the form, the renewals tab, starting a plan with fee/discount/payment through the form (all covered by API tests); actually scanning the QR with a phone (needs a real device).

**Known limits:** reminders aren't logged (Q15); no editing fee/discount after the plan starts (Q6); the void reason uses the browser's `prompt()`.

**Review fixes (2026-12-29, after a full testing pass):** recording a payment now locks the plan row (`WITH (UPDLOCK, HOLDLOCK, ROWLOCK)`), so double taps no longer deadlock or overpay (test: 8 parallel → 1 created). Removing a plan refreshes the fees screens.
