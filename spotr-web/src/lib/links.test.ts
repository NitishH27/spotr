import { describe, expect, it } from 'vitest'
import { upiAmount, upiLink } from './upi'
import { dueMessage, endingMessage, expiredMessage, missYouMessage, trialMessage, whatsappLink } from './whatsapp'

describe('upi', () => {
  it('formats the amount with two decimals', () => {
    expect(upiAmount(60000)).toBe('600.00')
    expect(upiAmount(35050)).toBe('350.50')
    expect(upiAmount(5)).toBe('0.05')
  })

  it('builds the standard link with every value encoded', () => {
    expect(upiLink({ upiId: 'irongym@okaxis', gymName: 'Iron & Steel Gym', amountMinor: 60000, note: 'monthly' }))
      .toBe('upi://pay?pa=irongym%40okaxis&pn=Iron%20%26%20Steel%20Gym&am=600.00&cu=INR&tn=monthly')
    expect(upiLink({ upiId: 'a@b', gymName: 'g', amountMinor: 100, note: 'x'.repeat(60) })).toContain(`tn=${'x'.repeat(40)}`)
  })
})

describe('whatsapp', () => {
  it('links to the number without + and encodes the text', () => {
    expect(whatsappLink('+919876543210', 'hi asha, ₹600')).toBe('https://wa.me/919876543210?text=hi%20asha%2C%20%E2%82%B9600')
  })

  it('writes friendly reminders', () => {
    const base = { memberName: 'Asha Patel', planName: 'monthly', gymName: 'iron house', upiId: 'irongym@okaxis' }
    expect(dueMessage({ ...base, balanceMinor: 60000 }))
      .toBe('hi Asha, ₹600 is due for your monthly plan at iron house. you can pay by UPI to irongym@okaxis or at the desk. thank you!')
    expect(dueMessage({ ...base, upiId: null, balanceMinor: 60000 })).toContain('you can pay at the desk.')
    expect(endingMessage({ ...base, endDate: '2027-02-14', priceMinor: 120000, today: '2027-02-10' }))
      .toBe('hi Asha, your monthly plan at iron house ends on 14 feb. renew at the desk or pay ₹1,200 by UPI to irongym@okaxis to keep going 💪')
    expect(endingMessage({ ...base, upiId: null, endDate: '2027-02-14', today: '2027-02-10' })).toContain('renew at the desk to keep going')
    expect(expiredMessage({ ...base, endDate: '2027-02-14', today: '2027-03-01' }))
      .toBe("hi Asha, your monthly plan at iron house ended on 14 feb. we'd love to see you back — renew at the desk or by UPI to irongym@okaxis.")
  })
  it('writes the "we miss you" note', () => {
    expect(missYouMessage({ memberName: 'Asha Patel', gymName: 'iron house' })).toBe('hi Asha, we miss you at iron house! see you soon? 💪')
  })

  it('writes the trial follow-up', () => {
    expect(trialMessage({ name: 'Asha Patel', gymName: 'iron house', day: '2026-12-31', today: '2026-12-29' }))
      .toBe('hi Asha, this is iron house. you asked for a free trial on 31 dec. what time suits you?')
  })
})
