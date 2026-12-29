import { gymToday, type IsoDate } from '../../lib/dates'
import { DAY_KEYS, type DayKey, type OpeningHours } from './api'

export const DAY_NAMES: Record<DayKey, string> = {
  mon: 'monday',
  tue: 'tuesday',
  wed: 'wednesday',
  thu: 'thursday',
  fri: 'friday',
  sat: 'saturday',
  sun: 'sunday',
}

const OPEN_DAY = { open: true, ranges: [{ from: '05:30', to: '11:00' }, { from: '16:00', to: '22:00' }] }

/** A typical gym week to start from: mornings and evenings, closed sunday. */
export const DEFAULT_HOURS: OpeningHours = {
  mon: OPEN_DAY,
  tue: OPEN_DAY,
  wed: OPEN_DAY,
  thu: OPEN_DAY,
  fri: OPEN_DAY,
  sat: OPEN_DAY,
  sun: { open: false, ranges: [] },
}

/** Same rules as OpeningHours.problem() on the server. Returns a message, or '' when fine. */
export function hoursProblem(hours: OpeningHours): string {
  for (const key of DAY_KEYS) {
    const day = hours[key]
    const name = DAY_NAMES[key]
    if (!day.open) continue
    if (day.ranges.length === 0) return `add opening times for ${name}`
    if (day.ranges.length > 2) return `use at most two time ranges on ${name}`
    const sorted = day.ranges.toSorted((a, b) => a.from.localeCompare(b.from))
    for (let i = 0; i < sorted.length; i++) {
      const r = sorted[i]
      if (!r.from || !r.to) return `add opening times for ${name}`
      if (r.from >= r.to) return `on ${name}, closing time must be after opening time`
      if (i > 0 && sorted[i - 1].to > r.from) return `the times on ${name} overlap`
    }
  }
  return ''
}

/** "2026-12-31" → "thu" (the day key used in opening hours). */
export function dayKeyOf(iso: IsoDate): DayKey {
  const [y, m, d] = iso.split('-').map(Number)
  return DAY_KEYS[(new Date(Date.UTC(y, m - 1, d)).getUTCDay() + 6) % 7] // getUTCDay: 0 = sunday
}

/** "05:30–11:00, 16:00–22:00" or "closed". */
export function hoursText(hours: OpeningHours, key: DayKey): string {
  const day = hours[key]
  return day.open && day.ranges.length > 0 ? day.ranges.map((r) => `${r.from}–${r.to}`).join(', ') : 'closed'
}

const kolkataTime = new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Kolkata', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })

/** Is the gym open at this moment, in gym time (Asia/Kolkata)? Ranges are from ≤ now < to. */
export function openNow(hours: OpeningHours, now: Date = new Date()): boolean {
  const day = hours[dayKeyOf(gymToday(now))]
  const time = kolkataTime.format(now) // "07:42": same-length strings compare like times
  return day.open && day.ranges.some((r) => r.from <= time && time < r.to)
}
