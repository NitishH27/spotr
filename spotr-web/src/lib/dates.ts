// Membership dates are plain calendar dates ("2027-02-14"), in the gym's time zone (Asia/Kolkata).
// They stay as these strings until shown; the maths below mirrors the API's MembershipDates.java.

export type IsoDate = string
export type DurationUnit = 'DAYS' | 'MONTHS'

const GYM_TIME_ZONE = 'Asia/Kolkata'
const MONTHS = ['jan', 'feb', 'mar', 'apr', 'may', 'jun', 'jul', 'aug', 'sep', 'oct', 'nov', 'dec']

/** Today's date at the gym, e.g. "2026-12-29". (en-CA formats dates as YYYY-MM-DD.) */
export function gymToday(now: Date = new Date()): IsoDate {
  return new Intl.DateTimeFormat('en-CA', { timeZone: GYM_TIME_ZONE }).format(now)
}

function parts(iso: IsoDate): [number, number, number] {
  const [y, m, d] = iso.split('-').map(Number)
  return [y, m, d]
}

// Date.UTC never shifts with the browser's time zone, so day maths can't go off by one.
function toIso(utcMs: number): IsoDate {
  return new Date(utcMs).toISOString().slice(0, 10)
}

export function addDays(iso: IsoDate, days: number): IsoDate {
  const [y, m, d] = parts(iso)
  return toIso(Date.UTC(y, m - 1, d + days))
}

/** Like Java's plusMonths: 31 jan + 1 month = 28 feb (29 in a leap year). */
export function addMonths(iso: IsoDate, months: number): IsoDate {
  const [y, m, d] = parts(iso)
  const lastDay = new Date(Date.UTC(y, m - 1 + months + 1, 0)).getUTCDate()
  return toIso(Date.UTC(y, m - 1 + months, Math.min(d, lastDay)))
}

/** The inclusive end date of a plan: same rule as MembershipDates.endDate on the API. */
export function membershipEnd(start: IsoDate, count: number, unit: DurationUnit): IsoDate {
  return addDays(unit === 'MONTHS' ? addMonths(start, count) : addDays(start, count), -1)
}

/** Whole days from a to b (positive when b is later). */
export function daysBetween(a: IsoDate, b: IsoDate): number {
  const [y1, m1, d1] = parts(a)
  const [y2, m2, d2] = parts(b)
  return Math.round((Date.UTC(y2, m2 - 1, d2) - Date.UTC(y1, m1 - 1, d1)) / 86_400_000)
}

/** "14 feb", or "14 feb 2027" when it isn't this year (THEME.md §10). */
export function formatDate(iso: IsoDate, today: IsoDate = gymToday()): string {
  const [y, m, d] = parts(iso)
  const sameYear = y === parts(today)[0]
  return `${d} ${MONTHS[m - 1]}${sameYear ? '' : ` ${y}`}`
}

/** "1 month", "3 months", "7 days". */
export function formatDuration(count: number, unit: DurationUnit): string {
  const word = unit === 'MONTHS' ? 'month' : 'day'
  return `${count} ${word}${count === 1 ? '' : 's'}`
}

export type MemberStatus = 'ACTIVE' | 'EXPIRING' | 'EXPIRED' | 'NO_PLAN'

/** The words on a status badge: "active", "expires in 3 days", "expired 5 days ago", "no plan". */
export function statusLabel(status: MemberStatus, endDate: IsoDate | null, today: IsoDate = gymToday()): string {
  if (status === 'NO_PLAN' || endDate === null) return 'no plan'
  const left = daysBetween(today, endDate)
  if (status === 'EXPIRING') return left === 0 ? 'expires today' : left === 1 ? 'expires tomorrow' : `expires in ${left} days`
  if (status === 'EXPIRED') return left === -1 ? 'expired yesterday' : `expired ${-left} days ago`
  return 'active'
}
