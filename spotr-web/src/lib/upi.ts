// UPI pay links (ARCHITECTURE.md §5, PRD-003 Q13). Any UPI app opens these; spotr never confirms the payment itself.

/** Paise → the "am" value UPI expects: always two decimals, no grouping. 60000 → "600.00". */
export function upiAmount(minor: number): string {
  return `${Math.floor(minor / 100)}.${String(minor % 100).padStart(2, '0')}`
}

/** upi://pay?pa=<UPI ID>&pn=<gym>&am=<amount>&cu=INR&tn=<note ≤ 40 chars>, every value URL-encoded. */
export function upiLink({ upiId, gymName, amountMinor, note }: { upiId: string; gymName: string; amountMinor: number; note: string }): string {
  const params = [
    ['pa', upiId],
    ['pn', gymName],
    ['am', upiAmount(amountMinor)],
    ['cu', 'INR'],
    ['tn', note.slice(0, 40)],
  ]
  return `upi://pay?${params.map(([k, v]) => `${k}=${encodeURIComponent(v)}`).join('&')}`
}
