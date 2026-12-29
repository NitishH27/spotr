import { MessageCircle, QrCode } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import Button from '../../components/Button'
import TextField from '../../components/TextField'
import QrImage from '../../components/QrImage'
import { ApiError } from '../../lib/api'
import { formatDate, gymToday } from '../../lib/dates'
import { formatRupees, parseRupees, rupeesInput } from '../../lib/money'
import { upiLink } from '../../lib/upi'
import { dueMessage, whatsappLink } from '../../lib/whatsapp'
import { useRecordPayment, useVoidPayment, type MemberDetail, type Membership, type PaymentMethod } from './api'

type Gym = { name: string; upiId: string | null }
const icon = { className: 'size-4', absoluteStrokeWidth: true, strokeWidth: 2, 'aria-hidden': true } as const

/** The money line of one membership: "due ₹1,500 · paid ₹1,000 · ₹500 left" or "paid ✓". */
export function MoneyLine({ m }: { m: Membership }) {
  return (
    <span className="text-sm tabular-nums">
      {m.balanceMinor === 0 ? (
        <span className="text-ok">{m.dueMinor === 0 ? 'free plan' : `paid ${formatRupees(m.paidMinor)} ✓`}</span>
      ) : (
        <>
          <span className="text-text-muted">due {formatRupees(m.dueMinor)} · paid {formatRupees(m.paidMinor)} · </span>
          <span className="font-semibold text-warn">{formatRupees(m.balanceMinor)} left</span>
        </>
      )}
    </span>
  )
}

/** Payments of one membership: record, UPI QR, WhatsApp reminder, and the list with "void" (PRD-003 §7). */
export default function PaymentPanel({ member, membership, gym }: { member: MemberDetail; membership: Membership; gym: Gym }) {
  const [mode, setMode] = useState<'idle' | 'record' | 'qr'>('idle')
  const voidPayment = useVoidPayment()
  const owes = membership.balanceMinor > 0

  const voidOne = (paymentId: string, amountMinor: number) => {
    const reason = window.prompt(`why void ${formatRupees(amountMinor)}? (e.g. "wrong member")`)
    if (reason && reason.trim()) voidPayment.mutate({ paymentId, reason: reason.trim() })
  }

  return (
    <div className="flex flex-col gap-3">
      <MoneyLine m={membership} />
      {owes ? (
        <div className="flex flex-wrap gap-2">
          <Button variant={mode === 'record' ? 'primary' : 'secondary'} onClick={() => setMode(mode === 'record' ? 'idle' : 'record')}>
            record payment
          </Button>
          <Button variant="secondary" className="ps-3.5" onClick={() => setMode(mode === 'qr' ? 'idle' : 'qr')}>
            <QrCode {...icon} />
            UPI QR
          </Button>
          <a
            href={whatsappLink(member.phone, dueMessage({ memberName: member.name, planName: membership.planName, gymName: gym.name, upiId: gym.upiId, balanceMinor: membership.balanceMinor }))}
            target="_blank"
            rel="noreferrer"
            className="inline-flex min-h-11 items-center gap-2 rounded-md ps-3.5 pe-4 text-sm font-medium text-text-muted hover:bg-surface-2 hover:text-text"
          >
            <MessageCircle {...icon} />
            remind on WhatsApp
          </a>
        </div>
      ) : null}
      {mode === 'record' ? <RecordForm memberId={member.id} membership={membership} onDone={() => setMode('idle')} /> : null}
      {mode === 'qr' ? <QrBox membership={membership} gym={gym} /> : null}

      {membership.payments.length > 0 ? (
        <ul className="flex flex-col gap-1 text-sm">
          {membership.payments.map((p) => (
            <li key={p.id} className="flex flex-wrap items-center gap-x-3 tabular-nums">
              <span className={p.voided ? 'text-text-faint line-through' : ''}>
                {formatRupees(p.amountMinor)} · {p.method === 'UPI' ? 'UPI' : 'cash'} · {formatDate(p.paidOn)}
                {p.note ? ` · ${p.note}` : ''}
              </span>
              {p.voided ? (
                <span className="text-xs text-text-muted">voided: {p.voidReason}</span>
              ) : (
                <button type="button" onClick={() => voidOne(p.id, p.amountMinor)} className="min-h-9 text-xs text-text-muted underline-offset-4 hover:text-danger hover:underline">
                  void
                </button>
              )}
            </li>
          ))}
        </ul>
      ) : null}
      {voidPayment.error ? <p role="alert" className="text-sm text-danger">{voidPayment.error.message}</p> : null}
    </div>
  )
}

function QrBox({ membership, gym }: { membership: Membership; gym: Gym }) {
  if (!gym.upiId) {
    return (
      <p className="text-sm text-text-muted">
        <Link to="/app/settings/gym" className="font-medium text-fr underline-offset-4 hover:underline">add your UPI ID</Link> in settings to show a QR.
      </p>
    )
  }
  const link = upiLink({ upiId: gym.upiId, gymName: gym.name, amountMinor: membership.balanceMinor, note: membership.planName })
  return (
    <div className="flex flex-col items-start gap-2">
      <QrImage link={link} label={`UPI QR to pay ${formatRupees(membership.balanceMinor)} to ${gym.upiId}`} />
      <p className="text-sm text-text-muted tabular-nums">
        {formatRupees(membership.balanceMinor)} to {gym.upiId}. once it shows in your UPI app, tap "record payment".
      </p>
    </div>
  )
}

function RecordForm({ memberId, membership, onDone }: { memberId: string; membership: Membership; onDone: () => void }) {
  const record = useRecordPayment(memberId)
  const [amount, setAmount] = useState(rupeesInput(membership.balanceMinor))
  const [method, setMethod] = useState<PaymentMethod>('UPI')
  const [paidOn, setPaidOn] = useState(gymToday())
  const [note, setNote] = useState('')
  const [errors, setErrors] = useState<Record<string, string>>({})

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const minor = parseRupees(amount)
    if (minor === null || minor < 100) {
      setErrors({ amountMinor: 'enter at least ₹1' })
      return
    }
    setErrors({})
    record.mutate({ membershipId: membership.id, amountMinor: minor, method, paidOn, note: note.trim() || undefined }, {
      onSuccess: onDone,
      onError: (err) => setErrors(err instanceof ApiError && Object.keys(err.errors).length > 0 ? err.errors : { general: err.message }),
    })
  }

  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4 rounded-lg border border-transparent bg-surface-2 p-4 shadow-border">
      <TextField label="amount" prefix="₹" inputMode="decimal" value={amount} onChange={(e) => setAmount(e.target.value)} error={errors.amountMinor} />
      <div className="flex gap-2" role="group" aria-label="payment method">
        {(['UPI', 'CASH'] as const).map((m) => (
          <button
            key={m}
            type="button"
            aria-pressed={method === m}
            onClick={() => setMethod(m)}
            className={`min-h-11 rounded-md px-4 text-sm font-medium ${method === m ? 'bg-fr text-on-fr' : 'bg-surface text-text-muted hover:text-text'}`}
          >
            {m === 'UPI' ? 'UPI' : 'cash'}
          </button>
        ))}
      </div>
      <TextField label="paid on" type="date" value={paidOn} max={gymToday()} onChange={(e) => setPaidOn(e.target.value)} error={errors.paidOn} className="[&_input]:[color-scheme:dark]" />
      <TextField label="note (optional)" value={note} maxLength={200} onChange={(e) => setNote(e.target.value)} placeholder="gpay ref, part payment…" />
      {errors.general ? <p role="alert" className="text-sm text-danger">{errors.general}</p> : null}
      <div className="flex gap-3">
        <Button type="submit" loading={record.isPending}>save payment</Button>
        <Button variant="ghost" onClick={onDone}>cancel</Button>
      </div>
    </form>
  )
}
