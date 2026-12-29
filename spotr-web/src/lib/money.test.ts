import { describe, expect, it } from 'vitest'
import { formatRupees, parseRupees, rupeesInput } from './money'

describe('formatRupees', () => {
  it('uses indian digit grouping and decimals only when needed', () => {
    expect(formatRupees(120000)).toBe('₹1,200')
    expect(formatRupees(10000000)).toBe('₹1,00,000')
    expect(formatRupees(35050)).toBe('₹350.50')
    expect(formatRupees(0)).toBe('₹0')
  })
})

describe('parseRupees', () => {
  it('reads what an owner types', () => {
    expect(parseRupees('1200')).toBe(120000)
    expect(parseRupees('1,200')).toBe(120000)
    expect(parseRupees('₹ 1,200.50')).toBe(120050)
    expect(parseRupees('350.5')).toBe(35050)
    expect(parseRupees('0')).toBe(0)
  })

  it('refuses anything that is not a price', () => {
    expect(parseRupees('')).toBeNull()
    expect(parseRupees('12.345')).toBeNull()
    expect(parseRupees('abc')).toBeNull()
    expect(parseRupees('-5')).toBeNull()
    expect(parseRupees('1.2.3')).toBeNull()
  })
})

describe('rupeesInput', () => {
  it('turns paise back into an editable box value', () => {
    expect(rupeesInput(120000)).toBe('1200')
    expect(rupeesInput(35050)).toBe('350.50')
  })
})
