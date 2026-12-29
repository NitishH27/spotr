import type { IsoDate } from '../../lib/dates'
import { parseRupees } from '../../lib/money'
import { isIndianMobile } from '../../lib/validation'
import type { Plan } from '../plans/api'
import type { Gender, MemberDetail, MembershipInput, PaymentMethod } from './api'

export type DetailsValue = { name: string; phone: string; gender: Gender | ''; dateOfBirth: string; emergencyPhone: string; notes: string }
export type DetailsErrors = Partial<Record<keyof DetailsValue, string>>

export const EMPTY_DETAILS: DetailsValue = { name: '', phone: '', gender: '', dateOfBirth: '', emergencyPhone: '', notes: '' }

/** A saved member → the edit form's starting values. */
export function detailsFrom(m: MemberDetail): DetailsValue {
  return {
    name: m.name,
    phone: m.phone.replace(/^\+91/, ''),
    gender: m.gender ?? '',
    dateOfBirth: m.dateOfBirth ?? '',
    emergencyPhone: (m.emergencyPhone ?? '').replace(/^\+91/, ''),
    notes: m.notes ?? '',
  }
}

/** Same rules as MemberRequest on the API, so most mistakes show before sending. */
export function checkDetails(v: DetailsValue): DetailsErrors {
  const e: DetailsErrors = {}
  if (!v.name.trim()) e.name = "enter the member's name"
  else if (v.name.trim().length > 60) e.name = '60 characters at most'
  if (!v.phone.trim()) e.phone = 'enter their mobile number'
  else if (!isIndianMobile(v.phone)) e.phone = 'enter a 10-digit indian mobile number'
  if (v.emergencyPhone.trim() && !isIndianMobile(v.emergencyPhone)) e.emergencyPhone = 'enter a 10-digit indian mobile number'
  if (v.notes.length > 500) e.notes = '500 characters at most'
  return e
}

/** The form → the API body (blank optional fields → null). */
export function detailsBody(v: DetailsValue) {
  return {
    name: v.name.trim(),
    phone: v.phone,
    gender: v.gender || null,
    dateOfBirth: v.dateOfBirth || null,
    emergencyPhone: v.emergencyPhone.trim() || null,
    notes: v.notes.trim() || null,
  }
}

export type MembershipValue = {
  planId: string
  startDate: IsoDate
  joiningFee: string // ₹ as typed; blank = none
  discount: string
  payNow: boolean
  payAmount: string // blank = the full total
  payMethod: PaymentMethod
}

export const emptyMembership = (startDate: IsoDate, planId = ''): MembershipValue => ({
  planId, startDate, joiningFee: '', discount: '', payNow: true, payAmount: '', payMethod: 'UPI',
})

export type MembershipErrors = Partial<Record<'planId' | 'startDate' | 'joiningFeeMinor' | 'discountMinor' | 'amountMinor' | 'paidOn', string>>

/** Total due for the current choices, or null if a money box can't be read yet. */
export function totalDue(plan: Plan, v: MembershipValue): number | null {
  const fee = v.joiningFee.trim() ? parseRupees(v.joiningFee) : 0
  const discount = v.discount.trim() ? parseRupees(v.discount) : 0
  return fee === null || discount === null ? null : plan.priceMinor + fee - discount
}

/**
 * The plan part of the form → the API body (PRD-003 Q10), or field errors. Blank fee/discount = none;
 * blank amount = the full total; "not paid yet" sends no payment.
 */
export function buildMembership(v: MembershipValue, plan: Plan): { input?: MembershipInput; errors: MembershipErrors } {
  const errors: MembershipErrors = {}
  const fee = v.joiningFee.trim() ? parseRupees(v.joiningFee) : 0
  const discount = v.discount.trim() ? parseRupees(v.discount) : 0
  if (fee === null) errors.joiningFeeMinor = 'enter an amount like 500'
  if (discount === null) errors.discountMinor = 'enter an amount like 200'
  const due = totalDue(plan, v)
  if (due !== null && due < 0) errors.discountMinor = 'the discount is bigger than the plan + fee'
  let amount = due ?? 0
  if (v.payNow && v.payAmount.trim()) {
    const typed = parseRupees(v.payAmount)
    if (typed === null || typed < 100) errors.amountMinor = 'enter at least ₹1'
    else amount = typed
  }
  if (Object.keys(errors).length > 0) return { errors }
  const pay = v.payNow && amount > 0
  return {
    errors,
    input: {
      planId: v.planId,
      startDate: v.startDate || undefined,
      joiningFeeMinor: fee ?? 0,
      discountMinor: discount ?? 0,
      payment: pay ? { amountMinor: amount, method: v.payMethod } : undefined,
    },
  }
}
