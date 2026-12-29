import { MessageCircle, Phone, Printer } from 'lucide-react'
import { Link, useSearchParams } from 'react-router'
import Button from '../../components/Button'
import QrImage from '../../components/QrImage'
import { formatDate } from '../../lib/dates'
import { missYouMessage, whatsappLink } from '../../lib/whatsapp'
import { useMe } from '../auth/api'
import { useCheckinCode, useInactive, useNewCheckinCode, useToday } from './api'

const TABS = [
  { key: 'today', label: 'today' },
  { key: 'inactive', label: 'inactive' },
  { key: 'poster', label: 'poster' },
] as const
type Tab = (typeof TABS)[number]['key']
const icon = { className: 'size-4', absoluteStrokeWidth: true, strokeWidth: 2, 'aria-hidden': true } as const
const timeFmt = new Intl.DateTimeFormat('en-IN', { timeZone: 'Asia/Kolkata', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })

/** /app/checkins: today · inactive · poster (PRD-005 §7). Tab and days live in the URL. */
export default function CheckInsPage() {
  const [params, setParams] = useSearchParams()
  const tab: Tab = TABS.some((t) => t.key === params.get('tab')) ? (params.get('tab') as Tab) : 'today'
  const setParam = (key: string, value: string) => setParams((p) => { p.set(key, value); return p }, { replace: true })

  return (
    <div className="flex max-w-3xl flex-col gap-5">
      <h1 className="font-display text-[28px] leading-[34px] font-semibold print:hidden">check-ins</h1>
      <div className="flex gap-2 print:hidden" role="group" aria-label="check-ins view">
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
      {tab === 'today' ? <TodayTab /> : tab === 'inactive' ? <InactiveTab days={Number(params.get('days') ?? 7)} onDays={(d) => setParam('days', String(d))} /> : <PosterTab />}
    </div>
  )
}

function TodayTab() {
  const today = useToday()
  if (today.isPending) return <p className="text-text-muted">loading…</p>
  if (today.isError) return <p className="text-danger">that didn't go through. try again?</p>
  return (
    <div className="flex flex-col gap-4">
      <p className="flex items-baseline gap-2">
        <span className="font-display text-[40px] leading-[44px] font-extrabold tabular-nums text-fr">{today.data.count}</span>
        <span className="text-text-muted">checked in today</span>
      </p>
      {today.data.items.length === 0 ? (
        <p className="text-text-muted">no check-ins yet today.</p>
      ) : (
        <ul className="flex flex-col divide-y divide-line rounded-lg border border-transparent bg-surface shadow-border">
          {today.data.items.map((r) => (
            <li key={r.memberId}>
              <Link to={`/app/members/${r.memberId}`} className="flex items-center gap-4 px-4 py-3 hover:bg-surface-2">
                <span className="w-12 text-sm text-text-muted tabular-nums">{timeFmt.format(new Date(r.checkedInAt))}</span>
                <span className="flex-1 font-medium">{r.name}</span>
                <span className="text-xs text-text-muted">{r.source === 'MEMBER' ? 'scanned' : 'desk'}</span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

function InactiveTab({ days, onDays }: { days: number; onDays: (d: number) => void }) {
  const safeDays = [7, 14, 30].includes(days) ? days : 7
  const inactive = useInactive(safeDays)
  const gymName = useMe().data?.gym?.name ?? ''
  return (
    <div className="flex flex-col gap-4">
      <label className="flex items-center gap-2 self-start text-sm text-text-muted">
        no visit in
        <select value={safeDays} onChange={(e) => onDays(Number(e.target.value))} className="min-h-11 rounded-sm border border-text-faint bg-surface-2 px-2 text-base text-text [color-scheme:dark]">
          {[7, 14, 30].map((d) => (
            <option key={d} value={d}>{d} days</option>
          ))}
        </select>
      </label>
      {inactive.isPending ? (
        <p className="text-text-muted">loading…</p>
      ) : inactive.isError ? (
        <p className="text-danger">that didn't go through. try again?</p>
      ) : inactive.data.length === 0 ? (
        <p className="text-text-muted">everyone on a plan has been in lately ✓</p>
      ) : (
        <ul className="flex flex-col divide-y divide-line rounded-lg border border-transparent bg-surface shadow-border">
          {inactive.data.map((m) => (
            <li key={m.id} className="flex flex-wrap items-center gap-x-3 gap-y-1 px-4 py-3">
              <Link to={`/app/members/${m.id}`} className="flex min-w-48 flex-1 flex-col">
                <span className="font-medium">{m.name}</span>
                <span className="text-sm text-text-muted">{m.lastVisit ? `last came ${formatDate(m.lastVisit)}` : 'never came'}</span>
              </Link>
              <a href={`tel:${m.phone}`} className="inline-flex min-h-11 items-center gap-2 rounded-md ps-3 pe-3.5 text-sm font-medium text-text-muted hover:bg-surface-2 hover:text-text">
                <Phone {...icon} />
                call
              </a>
              <a href={whatsappLink(m.phone, missYouMessage({ memberName: m.name, gymName }))} target="_blank" rel="noreferrer" className="inline-flex min-h-11 items-center gap-2 rounded-md ps-3 pe-3.5 text-sm font-medium text-text-muted hover:bg-surface-2 hover:text-text">
                <MessageCircle {...icon} />
                WhatsApp
              </a>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

function PosterTab() {
  const code = useCheckinCode()
  const renew = useNewCheckinCode()
  const gymName = useMe().data?.gym?.name ?? ''
  const link = code.data ? `${window.location.origin}/me/checkin?c=${code.data.code}` : ''

  const newCode = () => {
    if (window.confirm('make a new code? posters already printed will stop working.')) renew.mutate()
  }

  return (
    <div className="flex flex-col items-start gap-4">
      {/* what gets printed: gym name, QR, one line of instructions */}
      <div className="flex flex-col items-center gap-4 rounded-lg bg-white p-6 text-black print:p-0">
        <p className="font-display text-2xl font-semibold">{gymName}</p>
        {link ? <QrImage link={link} label={`check-in QR for ${gymName}`} /> : <div className="size-56" />}
        <p className="text-lg font-medium">scan to check in</p>
        <p className="text-sm">spotr.</p>
      </div>
      <div className="flex flex-wrap gap-2 print:hidden">
        <Button className="ps-3.5" onClick={() => window.print()}>
          <Printer {...icon} />
          print poster
        </Button>
        <Button variant="danger" onClick={newCode} loading={renew.isPending}>
          new code
        </Button>
      </div>
      <p className="text-sm text-text-muted print:hidden">members scan this with their phone camera. a new code stops old posters from working.</p>
    </div>
  )
}
