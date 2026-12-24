// Client-side checks that mirror the API's rules, so most mistakes show before sending.
// The API still checks everything; these only save a round trip.

const MOBILE = /^[6-9]\d{9}$/

/** True for a 10-digit Indian mobile, allowing spaces, dashes and a +91 / 91 prefix (same as PhoneNumbers.java). */
export function isIndianMobile(raw: string): boolean {
  if (!/^[+0-9\s-]+$/.test(raw)) return false
  let digits = raw.replace(/\D/g, '')
  if (digits.length === 12 && digits.startsWith('91')) digits = digits.slice(2)
  return MOBILE.test(digits)
}

export function isEmail(raw: string): boolean {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(raw.trim())
}
