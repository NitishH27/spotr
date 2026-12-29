import { MessageCircle } from 'lucide-react'
import { Link, useSearchParams } from 'react-router'
import Button from '../../components/Button'
import { formatDate, gymToday } from '../../lib/dates'
import { formatRupees } from '../../lib/money'
import { dueMessage, endingMessage, expiredMessage, whatsappLink } from '../../lib/whatsapp'
import { useMe } from '../auth/api'
import { useMembers } from '../members/api'
import StatusBadge from '../members/StatusBadge'
import { useDues, useFeeSummary, useMonthPayments } from './api'

const TABS = [
  { key: 'due', label: 'due' },
  { key: 'collected', label: 'collected' },
  { key: 'renewals', label: 'renewals' },
] as const
type Tab = (typeof TABS)[number]['key']

const MONTH_NAMES = ['jan', 'feb', 'mar', 'apr', 'may', 'jun', 'jul', 'aug', 'sep', 'oct', 'nov', 'dec']

/** The last 12 months, newest first: [{ value: "2026-12", label: "dec 2026" }, …]. */
function recentMonths(today: string) {
  const [y, m] = today.split('-').map(Number)
  return Array.from({ length: 12 }, (_, i) => {
    const d = new Date(Date.UTC(y, m - 1 - i, 1))
    const value = `${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, '0')}`
    return { value, label: `${MONTH_NAMES[d.getUTCMonth()]} ${d.getUTCFullYear()}` }
  })
}

const remindClass = 'inline-flex min-h-11 items-center gap-2 rounded-md ps-3 pe-3.5 text-sm font-medium text-text-muted hover:bg-surface-2 hover:text-text'
const remindIcon = { className: 'size-4', absoluteStrokeWidth: true, strokeWidth: 2, 'aria-hidden': true } as const

/** /app/fees: due · collected · renewals (PRD-003 §5.9–5.11). The tab and month live in the URL. */
export default function FeesPage() {
  const [params, setParams] = useSearchParams()
  const tab: Tab = TABS.some((t) => t.key === params.get('tab')) ? (params.get('tab') as Tab) : 'due'
  const setParam = (key: string, value: string) => setParams((p) => { p.set(key, value); return p }, { replace: true })

  return (
    <div className="flex max-w-3xl flex-col gap-5">
      <h1 className="font-display text-[28px] leading-[34px] font-semibold">fees</h1>
      <div className="flex gap-2" role="group" aria-label="fees view">
        {TABS.map((t) => (
          <button
            key={t.key}
            type="button"
            aria-pressed={tab === t.key}
            onClick={() => setParam('tab', t.key)}
            className={`min-h-11 rounded-full px-4 text-sm font-medium ${tab === t.key ? 'bg-fr text-on-fr' : 'bg-surface-2 text-text-muted hover:text-text'}`}
          >
            {t.label}
          </button>
        ))}
      </div>
      {tab === 'due' ? <DueTab /> : tab === 'collected' ? <CollectedTab month={params.get('month') ?? ''} onMonth={(m) => setParam('month', m)} /> : <RenewalsTab />}
    </div>
  )
}

function DueTab() {
  const dues = useDues()
  const gym = useMe().data?.gym
  const rows = dues.data?.pages.flatMap((p) => p.items) ?? []
  if (dues.isPending) return <p className="text-text-muted">loading…</p>
  if (dues.isError) return <p className="text-danger">that didn't go through. try again?</p>
  if (rows.length === 0) return <p className="text-text-muted">nothing due. everyone's paid up ✓</p>
  return (
    <div className="flex flex-col gap-3">
      <ul className="flex flex-col divide-y divide-line rounded-lg border border-transparent bg-surface shadow-border">
        {rows.map((r) => (
          <li key={r.membershipId} className="flex flex-wrap items-center gap-x-4 gap-y-1 px-4 py-3">
            <Link to={`/app/members/${r.memberId}`} className="flex min-w-48 flex-1 flex-col">
              <span className="font-medium">{r.name}</span>
              <span className="text-sm text-text-muted tabular-nums">
                {r.planName} · {formatDate(r.startDate)} – {formatDate(r.endDate)}
              </span>
            </Link>
            <span className="font-semibold text-warn tabular-nums">{formatRupees(r.balanceMinor)} left</span>
            <a
              href={whatsappLink(r.phone, dueMessage({ memberName: r.name, planName: r.planName, gymName: gym?.name ?? '', upiId: gym?.upiId ?? null, balanceMinor: r.balanceMinor }))}
              target="_blank"
              rel="noreferrer"
              className={remindClass}
            >
              <MessageCircle {...remindIcon} />
              remind
            </a>
          </li>
        ))}
      </ul>
      {dues.hasNextPage ? (
        <Button variant="secondary" className="self-center" onClick={() => dues.fetchNextPage()} loading={dues.isFetchingNextPage}>
          load more
        </Button>
      ) : null}
    </div>
  )
}

function CollectedTab({ month, onMonth }: { month: string; onMonth: (m: string) => void }) {
  const months = recentMonths(gymToday())
  const selected = month || months[0].value
  const summary = useFeeSummary(selected)
  const payments = useMonthPayments(selected)
  const totals = [
    { label: 'collected', value: summary.data?.collectedMinor },
    { label: 'UPI', value: summary.data?.upiMinor },
    { label: 'cash', value: summary.data?.cashMinor },
  ]
  return (
    <div className="flex flex-col gap-4">
      <label className="flex items-center gap-2 self-start text-sm text-text-muted">
        month
        <select value={selected} onChange={(e) => onMonth(e.target.value)} className="min-h-11 rounded-sm border border-text-faint bg-surface-2 px-2 text-base text-text [color-scheme:dark]">
          {months.map((m) => (
            <option key={m.value} value={m.value}>{m.label}</option>
          ))}
        </select>
      </label>
      <ul className="grid grid-cols-3 gap-3">
        {totals.map((t) => (
          <li key={t.label} className="flex flex-col gap-1 rounded-lg border border-transparent bg-surface p-4 shadow-border">
            <span className="font-display text-2xl leading-8 font-semibold tabular-nums">{t.value === undefined ? '–' : formatRupees(t.value)}</span>
            <span className="text-sm text-text-muted">{t.label}</span>
          </li>
        ))}
      </ul>
      {payments.data && payments.data.length > 0 ? (
        <ul className="flex flex-col divide-y divide-line rounded-lg border border-transparent bg-surface shadow-border">
          {payments.data.map((p) => (
            <li key={p.id} className={`flex flex-wrap items-center gap-x-4 px-4 py-3 tabular-nums ${p.voided ? 'text-text-faint line-through' : ''}`}>
              <Link to={`/app/members/${p.memberId}`} className="flex-1 font-medium">{p.name}</Link>
              <span className="text-sm text-text-muted">{p.planName} · {p.method === 'UPI' ? 'UPI' : 'cash'} · {formatDate(p.paidOn)}</span>
              <span className="font-semibold">{formatRupees(p.amountMinor)}</span>
            </li>
          ))}
        </ul>
      ) : payments.data ? (
        <p className="text-text-muted">no payments this month yet.</p>
      ) : null}
    </div>
  )
}

function RenewalsTab() {
  const expiring = useMembers({ q: '', status: 'EXPIRING', sort: 'endDate' })
  const expired = useMembers({ q: '', status: 'EXPIRED', sort: 'endDate' })
  const gym = useMe().data?.gym
  const rows = [...(expiring.data?.pages.flatMap((p) => p.items) ?? []), ...(expired.data?.pages.flatMap((p) => p.items) ?? [])]
  if (expiring.isPending || expired.isPending) return <p className="text-text-muted">loading…</p>
  if (rows.length === 0) return <p className="text-text-muted">no renewals coming up.</p>
  return (
    <ul className="flex flex-col divide-y divide-line rounded-lg border border-transparent bg-surface shadow-border">
      {rows.map((m) => {
        const make = m.status === 'EXPIRING' ? endingMessage : expiredMessage
        const text = m.endDate ? make({ memberName: m.name, planName: m.planName ?? 'plan', gymName: gym?.name ?? '', upiId: gym?.upiId ?? null, endDate: m.endDate }) : ''
        return (
          <li key={m.id} className="flex flex-wrap items-center gap-x-4 gap-y-1 px-4 py-3">
            <Link to={`/app/members/${m.id}`} className="flex min-w-48 flex-1 flex-col">
              <span className="font-medium">{m.name}</span>
              <span className="text-sm text-text-muted">{m.planName}</span>
            </Link>
            <StatusBadge status={m.status} endDate={m.endDate} />
            <a href={whatsappLink(m.phone, text)} target="_blank" rel="noreferrer" className={remindClass}>
              <MessageCircle {...remindIcon} />
              remind
            </a>
            <Link to={`/app/members/${m.id}?renew=1`} className="inline-flex min-h-11 items-center rounded-md border border-transparent bg-surface-2 px-4 text-sm font-medium shadow-border hover:shadow-border-hover">
              renew
            </Link>
          </li>
        )
      })}
    </ul>
  )
}
