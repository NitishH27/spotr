// Money arrives from the API as paise (`priceMinor: 120000` = ₹1,200). It is only ever shown or read through here.

const WHOLE = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 })
const PAISE = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', minimumFractionDigits: 2 })

/** 120000 → "₹1,200", 10000000 → "₹1,00,000", 35050 → "₹350.50" (decimals only when needed, THEME.md §10). */
export function formatRupees(minor: number): string {
  return minor % 100 === 0 ? WHOLE.format(minor / 100) : PAISE.format(minor / 100)
}

/** What the owner typed → paise. Accepts "1200", "1,200", "₹1,200.5", "350.50". Returns null if it isn't a price. */
export function parseRupees(text: string): number | null {
  const cleaned = text.replace(/[₹,\s]/g, '')
  const match = /^(\d{1,9})(?:\.(\d{1,2}))?$/.exec(cleaned)
  if (!match) return null
  // Whole numbers only: no floating point, so 0.1 + 0.2 problems can't happen.
  return Number(match[1]) * 100 + Number((match[2] ?? '').padEnd(2, '0'))
}

/** Paise → the plain text a price box starts with: 120000 → "1200", 35050 → "350.50". */
export function rupeesInput(minor: number): string {
  return minor % 100 === 0 ? String(minor / 100) : (minor / 100).toFixed(2)
}
