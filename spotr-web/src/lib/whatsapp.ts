// WhatsApp click-to-chat reminders (ARCHITECTURE.md §6, PRD-003 Q14). The owner taps, WhatsApp opens with the text
// ready, and the owner presses send. Wording follows THEME.md §10: friendly, never shaming.
import { formatDate, type IsoDate } from './dates'
import { formatRupees } from './money'

/** "+919876543210" → https://wa.me/919876543210?text=… */
export function whatsappLink(phoneE164: string, text: string): string {
  return `https://wa.me/${phoneE164.replace(/\D/g, '')}?text=${encodeURIComponent(text)}`
}

const firstName = (name: string) => name.trim().split(/\s+/)[0]

type Base = { memberName: string; planName: string; gymName: string; upiId: string | null }

/** "hi asha, ₹600 is due for your monthly plan at iron house. you can pay by UPI to x@y or at the desk. thank you!" */
export function dueMessage({ memberName, planName, gymName, upiId, balanceMinor }: Base & { balanceMinor: number }): string {
  const pay = upiId ? `you can pay by UPI to ${upiId} or at the desk` : 'you can pay at the desk'
  return `hi ${firstName(memberName)}, ${formatRupees(balanceMinor)} is due for your ${planName} plan at ${gymName}. ${pay}. thank you!`
}

function renewHow(upiId: string | null, priceMinor: number | null): string {
  if (upiId && priceMinor !== null) return `renew at the desk or pay ${formatRupees(priceMinor)} by UPI to ${upiId}`
  if (upiId) return `renew at the desk or by UPI to ${upiId}`
  return 'renew at the desk'
}

/** Plan ending soon. `priceMinor` is left out where the screen doesn't know the renewal price. */
export function endingMessage({ memberName, planName, gymName, upiId, endDate, priceMinor = null, today }:
  Base & { endDate: IsoDate; priceMinor?: number | null; today?: IsoDate }): string {
  return `hi ${firstName(memberName)}, your ${planName} plan at ${gymName} ends on ${formatDate(endDate, today)}. ${renewHow(upiId, priceMinor)} to keep going 💪`
}

export function expiredMessage({ memberName, planName, gymName, upiId, endDate, priceMinor = null, today }:
  Base & { endDate: IsoDate; priceMinor?: number | null; today?: IsoDate }): string {
  return `hi ${firstName(memberName)}, your ${planName} plan at ${gymName} ended on ${formatDate(endDate, today)}. we'd love to see you back — ${renewHow(upiId, priceMinor)}.`
}

/** For members on a running plan who stopped coming (PRD-005 Q13): "hi asha, we miss you at iron house! see you soon? 💪" */
export function missYouMessage({ memberName, gymName }: { memberName: string; gymName: string }): string {
  return `hi ${firstName(memberName)}, we miss you at ${gymName}! see you soon? 💪`
}

/** Owner → someone who asked for a free trial (PRD-007). */
export function trialMessage({ name, gymName, day, today }: { name: string; gymName: string; day: IsoDate; today?: IsoDate }): string {
  return `hi ${firstName(name)}, this is ${gymName}. you asked for a free trial on ${formatDate(day, today)}. what time suits you?`
}
