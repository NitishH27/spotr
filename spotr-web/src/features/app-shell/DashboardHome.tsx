import { ChevronRight, ExternalLink, Info, UserPlus } from 'lucide-react'
import { Link } from 'react-router'
import { useMe } from '../auth/api'
import { formatRupees } from '../../lib/money'
import { useFeeSummary } from '../fees/api'
import { useToday } from '../attendance/api'
import { useMemberSummary } from '../members/api'
import { useLeadSummary } from '../leads/api'

const CARDS = [
  { key: 'active', label: 'active', status: 'ACTIVE', tone: 'text-ok' },
  { key: 'expiring', label: 'expiring this week', status: 'EXPIRING', tone: 'text-warn' },
  { key: 'expired', label: 'expired', status: 'EXPIRED', tone: 'text-danger' },
] as const

/** Dashboard home: gym name, public page link, new trial requests (PRD-007), member counts (PRD-002 Q16), check-ins, fees, UPI nudge. */
export default function DashboardHome() {
  const gym = useMe().data?.gym
  const summary = useMemberSummary()
  const fees = useFeeSummary()
  const checkins = useToday()
  const leads = useLeadSummary()
  if (!gym) return null // the /app guard guarantees a gym

  return (
    <div className="flex flex-col gap-6">
      <div className="flex flex-col gap-2">
        <h1 className="font-display text-[28px] leading-[34px] font-semibold break-words">{gym.name}</h1>
        <a href={`/g/${gym.slug}`} target="_blank" rel="noreferrer" className="inline-flex min-h-11 items-center gap-2 self-start text-sm text-text-muted underline-offset-4 hover:text-text hover:underline">
          <span className="break-all">
            {window.location.host}/g/{gym.slug}
          </span>
          <ExternalLink className="size-4 shrink-0" absoluteStrokeWidth strokeWidth={1.5} aria-hidden="true" />
          <span className="sr-only">(opens your public page in a new tab)</span>
        </a>
      </div>

      {leads.data && leads.data.newCount > 0 ? (
        <Link to="/app/leads" className="flex min-h-11 items-center gap-3 rounded-lg border border-transparent bg-surface p-4 shadow-border hover:shadow-border-hover">
          <UserPlus className="size-5 shrink-0 text-accent" absoluteStrokeWidth strokeWidth={2} aria-hidden="true" />
          <span className="flex-1 font-medium"><span className="tabular-nums">{leads.data.newCount}</span> new trial {leads.data.newCount === 1 ? 'request' : 'requests'}</span>
          <ChevronRight className="size-5 text-text-muted" absoluteStrokeWidth strokeWidth={1.5} aria-hidden="true" />
        </Link>
      ) : null}

      {/* one grid of six (better-layout): 3 + 1 + 2 on phones and tablets, two rows of three from xl */}
      <ul className="grid grid-cols-6 gap-3 xl:grid-cols-3">
        {CARDS.map((card) => (
          <li key={card.key} className="col-span-2 xl:col-span-1">
            <Link
              to={`/app/members?status=${card.status}`}
              className="flex h-full flex-col gap-1 rounded-lg border border-transparent bg-surface p-4 shadow-border hover:shadow-border-hover"
            >
              <span className={`font-display text-[28px] leading-[34px] font-semibold tabular-nums ${card.tone}`}>
                {summary.data ? summary.data[card.key] : '–'}
              </span>
              <span className="text-sm text-text-muted">{card.label}</span>
            </Link>
          </li>
        ))}
        <li className="col-span-6 xl:col-span-1">
          <Link to="/app/checkins" className="flex h-full items-baseline gap-2 rounded-lg border border-transparent bg-surface p-4 shadow-border hover:shadow-border-hover xl:flex-col xl:gap-1">
            <span className="font-display text-[28px] leading-[34px] font-semibold tabular-nums text-accent">{checkins.data ? checkins.data.count : '–'}</span>
            <span className="text-sm text-text-muted">checked in today</span>
          </Link>
        </li>
        <li className="col-span-3 xl:col-span-1">
          <Link to="/app/fees?tab=collected" className="flex h-full flex-col gap-1 rounded-lg border border-transparent bg-surface p-4 shadow-border hover:shadow-border-hover">
            <span className="font-display text-[28px] leading-[34px] font-semibold tabular-nums">{fees.data ? formatRupees(fees.data.collectedMinor) : '–'}</span>
            <span className="text-sm text-text-muted">collected this month</span>
          </Link>
        </li>
        <li className="col-span-3 xl:col-span-1">
          <Link to="/app/fees?tab=due" className="flex h-full flex-col gap-1 rounded-lg border border-transparent bg-surface p-4 shadow-border hover:shadow-border-hover">
            <span className="font-display text-[28px] leading-[34px] font-semibold tabular-nums text-warn">{fees.data ? formatRupees(fees.data.dueMinor) : '–'}</span>
            <span className="text-sm text-text-muted">due{fees.data ? ` from ${fees.data.dueCount}` : ''}</span>
          </Link>
        </li>
      </ul>

      {gym.upiId ? null : (
        <Link
          to="/app/settings/gym"
          className="flex min-h-11 items-center gap-3 rounded-lg border border-transparent bg-surface p-4 shadow-border hover:shadow-border-hover"
        >
          <Info className="size-5 shrink-0 text-warn" absoluteStrokeWidth strokeWidth={2} aria-hidden="true" />
          <span className="flex-1 font-medium">add your UPI ID to collect fees</span>
          <ChevronRight className="size-5 text-text-muted" absoluteStrokeWidth strokeWidth={1.5} aria-hidden="true" />
        </Link>
      )}
    </div>
  )
}
