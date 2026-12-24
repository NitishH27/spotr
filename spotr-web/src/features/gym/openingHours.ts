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
