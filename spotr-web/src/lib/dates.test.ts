import { describe, expect, it } from 'vitest'
import { addMonths, daysBetween, formatDate, formatDuration, gymToday, membershipEnd, statusLabel } from './dates'

describe('membershipEnd (same cases as MembershipDatesTest.java)', () => {
  it('months', () => {
    expect(membershipEnd('2027-01-15', 1, 'MONTHS')).toBe('2027-02-14')
    expect(membershipEnd('2027-01-15', 3, 'MONTHS')).toBe('2027-04-14')
    expect(membershipEnd('2027-01-15', 12, 'MONTHS')).toBe('2028-01-14')
    expect(membershipEnd('2027-01-01', 1, 'MONTHS')).toBe('2027-01-31')
  })

  it('month ends and leap years', () => {
    expect(membershipEnd('2027-01-31', 1, 'MONTHS')).toBe('2027-02-27')
    expect(membershipEnd('2028-01-31', 1, 'MONTHS')).toBe('2028-02-28')
    expect(membershipEnd('2028-02-29', 12, 'MONTHS')).toBe('2029-02-27')
    expect(addMonths('2027-03-31', 1)).toBe('2027-04-30')
  })

  it('days', () => {
    expect(membershipEnd('2027-01-15', 1, 'DAYS')).toBe('2027-01-15')
    expect(membershipEnd('2027-01-15', 7, 'DAYS')).toBe('2027-01-21')
    expect(membershipEnd('2027-01-01', 365, 'DAYS')).toBe('2027-12-31')
    expect(membershipEnd('2028-02-28', 2, 'DAYS')).toBe('2028-02-29')
  })
})

describe('gymToday', () => {
  it('is the date in India, not UTC', () => {
    // 20:00 UTC on 14 feb is 01:30 on 15 feb in India
    expect(gymToday(new Date('2027-02-14T20:00:00Z'))).toBe('2027-02-15')
    expect(gymToday(new Date('2027-02-14T10:00:00Z'))).toBe('2027-02-14')
  })
})

describe('labels', () => {
  it('formats dates like people talk', () => {
    expect(formatDate('2027-02-14', '2027-01-01')).toBe('14 feb')
    expect(formatDate('2028-02-14', '2027-01-01')).toBe('14 feb 2028')
    expect(daysBetween('2027-02-10', '2027-02-14')).toBe(4)
    expect(formatDuration(1, 'MONTHS')).toBe('1 month')
    expect(formatDuration(7, 'DAYS')).toBe('7 days')
  })

  it('status badges always have words', () => {
    const today = '2027-02-10'
    expect(statusLabel('ACTIVE', '2027-03-10', today)).toBe('active')
    expect(statusLabel('EXPIRING', '2027-02-10', today)).toBe('expires today')
    expect(statusLabel('EXPIRING', '2027-02-11', today)).toBe('expires tomorrow')
    expect(statusLabel('EXPIRING', '2027-02-13', today)).toBe('expires in 3 days')
    expect(statusLabel('EXPIRED', '2027-02-09', today)).toBe('expired yesterday')
    expect(statusLabel('EXPIRED', '2027-02-05', today)).toBe('expired 5 days ago')
    expect(statusLabel('NO_PLAN', null, today)).toBe('no plan')
  })
})
