import { describe, expect, it } from 'vitest'
import { DEFAULT_HOURS, dayKeyOf, hoursText, openNow } from './openingHours'

describe('opening hours helpers', () => {
  it('finds the weekday of a date', () => {
    expect(dayKeyOf('2026-12-31')).toBe('thu')
    expect(dayKeyOf('2027-01-03')).toBe('sun')
  })

  it('writes the hours of a day', () => {
    const hours = { ...DEFAULT_HOURS, mon: { open: true, ranges: [{ from: '05:30', to: '11:00' }, { from: '16:00', to: '22:00' }] }, sun: { open: false, ranges: [] } }
    expect(hoursText(hours, 'mon')).toBe('05:30–11:00, 16:00–22:00')
    expect(hoursText(hours, 'sun')).toBe('closed')
  })

  it('knows if the gym is open now, in India time', () => {
    const hours = { ...DEFAULT_HOURS, thu: { open: true, ranges: [{ from: '05:30', to: '11:00' }] } }
    // 2026-12-31 02:00 UTC = 07:30 in Kolkata, a thursday
    expect(openNow(hours, new Date('2026-12-31T02:00:00Z'))).toBe(true)
    // 05:30 UTC = 11:00 in Kolkata: closing time is not open
    expect(openNow(hours, new Date('2026-12-31T05:30:00Z'))).toBe(false)
    // 2026-12-30 23:30 UTC = 05:00 thursday in Kolkata: before opening
    expect(openNow(hours, new Date('2026-12-30T23:30:00Z'))).toBe(false)
  })
})
