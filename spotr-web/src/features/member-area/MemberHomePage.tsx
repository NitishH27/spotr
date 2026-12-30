import { MessageCircle, Phone } from 'lucide-react'
import { useNavigate } from 'react-router'
import Button from '../../components/Button'
import ThemeSwitch from '../../components/ThemeSwitch'
import Wordmark from '../../components/Wordmark'
import { daysBetween, formatDate, gymToday } from '../../lib/dates'
import { formatRupees } from '../../lib/money'
import { upiLink } from '../../lib/upi'
import { whatsappLink } from '../../lib/whatsapp'
import { DAY_KEYS } from '../gym/api'
import { DAY_NAMES, dayKeyOf, hoursText } from '../gym/openingHours'
import StatusBadge from '../members/StatusBadge'
import { useMemberHome, useSaveMemberColours, type MemberHome } from './api'
import { useMemberAuth } from './useMemberAuth'
import ColourSettings from '../../components/ColourSettings'

const icon = { className: 'size-4', absoluteStrokeWidth: true, strokeWidth: 2, 'aria-hidden': true } as const

/** /me: the member's own page (PRD-004 §7). Phone-first, one column. */
export default function MemberHomePage() {
  const { status } = useMemberAuth()
  const home = useMemberHome(status === 'signedIn')
  if (home.isPending) return <p className="p-6 text-text-muted">loading…</p>
  if (home.isError) return <p className="p-6 text-danger">that didn't go through. try again?</p>
  return <Home data={home.data} />
}

/** The big number: "23 days left", "ends today", "ended 5 days ago", "starts 5 jan". */
function BigDays({ data, today }: { data: MemberHome; today: string }) {
  const latest = data.latest
  if (!latest) return <p className="text-text-muted">no plan yet. ask at the desk.</p>
  if (latest.startDate > today) {
    return <p className="font-display text-[28px] leading-[34px] font-semibold">starts {formatDate(latest.startDate, today)}</p>
  }
  const left = daysBetween(today, latest.endDate)
  if (left < 0) return <p className="font-display text-[28px] leading-[34px] font-semibold text-danger">ended {-left === 1 ? 'yesterday' : `${-left} days ago`}</p>
  if (left === 0) return <p className="font-display text-[40px] leading-[44px] font-extrabold tracking-[-0.02em] text-warn">ends today</p>
  return (
    <p className="flex items-baseline gap-2">
      <span className={`font-display text-[64px] leading-none font-extrabold tracking-[-0.02em] tabular-nums ${data.status === 'EXPIRING' ? 'text-warn' : 'text-accent'}`}>{left}</span>
      <span className="text-text-muted">{left === 1 ? 'day left' : 'days left'}</span>
    </p>
  )
}

function Home({ data }: { data: MemberHome }) {
  const { signOut } = useMemberAuth()
  const navigate = useNavigate()
  const today = gymToday()
  const { gym, latest } = data
  const balance = latest?.balanceMinor ?? 0
  const payAmount = balance > 0 ? balance : data.renewMinor
  const payLink = payAmount && gym.upiId && latest
    ? upiLink({ upiId: gym.upiId, gymName: gym.name, amountMinor: payAmount, note: `${latest.planName} ${data.name}` })
    : null

  return (
    <main className="mx-auto flex w-full max-w-md flex-col gap-6 px-4 py-8">
      <div className="flex items-center justify-between">
        <Wordmark size="sm" />
        <span className="text-sm text-text-muted">{gym.name}</span>
      </div>

      <section className="flex flex-col gap-3">
        <h1 className="text-text-muted">hi {data.name.split(' ')[0]}</h1>
        <BigDays data={data} today={today} />
        <p className="text-sm tabular-nums">
          {data.checkedInToday ? <span className="text-ok">checked in today ✓ · </span> : null}
          <span className="text-text-muted">{data.visitsThisMonth} {data.visitsThisMonth === 1 ? 'visit' : 'visits'} this month</span>
        </p>
        {latest ? (
          <div className="flex flex-wrap items-center gap-2 text-sm text-text-muted tabular-nums">
            <StatusBadge status={data.status} endDate={latest.endDate} />
            {latest.planName} · {formatDate(latest.startDate, today)} – {formatDate(latest.endDate, today)}
          </div>
        ) : null}
      </section>

      {payAmount ? (
        <section className="flex flex-col gap-3 rounded-lg border border-transparent bg-surface p-4 shadow-border">
          <p className="font-medium tabular-nums">
            {balance > 0 ? `${formatRupees(balance)} left to pay` : `renew your ${latest?.planName} plan: ${formatRupees(payAmount)}`}
          </p>
          {payLink ? (
            <a href={payLink} className="inline-flex min-h-11 items-center justify-center rounded-md bg-fr shadow-fr px-4 font-semibold text-on-fr hover:brightness-95">
              pay {formatRupees(payAmount)} by UPI
            </a>
          ) : (
            <p className="text-sm text-text-muted">pay at the desk.</p>
          )}
          <p className="text-sm text-text-muted">after paying, show the desk your UPI receipt so they can mark it paid.</p>
        </section>
      ) : null}

      {data.payments.length > 0 ? (
        <section className="flex flex-col gap-2">
          <h2 className="font-display text-xl leading-7 font-semibold">payments</h2>
          <ul className="flex flex-col divide-y divide-line rounded-lg border border-transparent bg-surface text-sm shadow-border">
            {data.payments.map((p, i) => (
              <li key={i} className="flex justify-between gap-3 px-4 py-3 tabular-nums">
                <span className="text-text-muted">{formatDate(p.paidOn, today)} · {p.planName} · {p.method === 'UPI' ? 'UPI' : 'cash'}</span>
                <span className="font-medium">{formatRupees(p.amountMinor)}</span>
              </li>
            ))}
          </ul>
        </section>
      ) : null}

      <GymCard gym={gym} today={today} />
      <ThemeSwitch />
      <MyColours data={data} />

      <Button variant="ghost" className="self-start" onClick={async () => { await signOut(); navigate('/me/signin', { replace: true }) }}>
        sign out
      </Button>
    </main>
  )
}

function GymCard({ gym, today }: { gym: MemberHome['gym']; today: string }) {
  const todayKey = dayKeyOf(today)
  return (
    <section className="flex flex-col gap-3 rounded-lg border border-transparent bg-surface p-4 shadow-border">
      <h2 className="font-display text-xl leading-7 font-semibold">{gym.name}</h2>
      <p className="text-sm text-text-muted">{[gym.addressLine, gym.area, gym.city, gym.pincode].filter(Boolean).join(', ')}</p>
      <p className="text-sm tabular-nums">today: {hoursText(gym.openingHours, todayKey)}</p>
      <details>
        <summary className="min-h-11 cursor-pointer py-2 text-sm font-medium text-text-muted">all timings</summary>
        <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-1 text-sm tabular-nums">
          {DAY_KEYS.map((k) => (
            <div key={k} className="contents">
              <dt className={k === todayKey ? 'font-medium' : 'text-text-muted'}>{DAY_NAMES[k]}</dt>
              <dd>{hoursText(gym.openingHours, k)}</dd>
            </div>
          ))}
        </dl>
      </details>
      <div className="flex flex-wrap gap-2">
        <a href={`tel:${gym.contactPhone}`} className="inline-flex min-h-11 items-center gap-2 rounded-md border border-transparent bg-surface-2 ps-3.5 pe-4 text-sm font-medium shadow-border">
          <Phone {...icon} />
          call
        </a>
        <a href={whatsappLink(gym.contactPhone, 'hi!')} target="_blank" rel="noreferrer" className="inline-flex min-h-11 items-center gap-2 rounded-md border border-transparent bg-surface-2 ps-3.5 pe-4 text-sm font-medium shadow-border">
          <MessageCircle {...icon} />
          WhatsApp
        </a>
      </div>
    </section>
  )
}

/** The member's own colours, over the gym's (PRD-010), folded away until opened. */
function MyColours({ data }: { data: MemberHome }) {
  const save = useSaveMemberColours()
  return (
    <details className="rounded-lg border border-transparent bg-surface p-4 shadow-border">
      <summary className="min-h-11 cursor-pointer content-center font-medium">my colours</summary>
      <p className="mt-1 mb-4 text-sm text-text-muted">only you see these. without them you see {data.gym.name}'s colours.</p>
      <ColourSettings value={data.colours} fallback={data.gym.colours} saving={save.isPending} saved={save.isSuccess}
        error={save.error?.message} resetLabel="use gym colours" onSave={(c) => save.mutate(c)} />
    </details>
  )
}
