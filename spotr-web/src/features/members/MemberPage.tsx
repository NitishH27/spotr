import { MessageCircle, Phone } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'
import Button from '../../components/Button'
import { ApiError } from '../../lib/api'
import { addDays, formatDate, formatDuration, gymToday, type IsoDate } from '../../lib/dates'
import { formatRupees } from '../../lib/money'
import { endingMessage, expiredMessage, whatsappLink } from '../../lib/whatsapp'
import { useIsOwner, useMe } from '../auth/api'
import { usePlans } from '../plans/api'
import { useMember, useRemoveMembership, useSetMemberArchived, useStaffCheckIn, useStartPlan, useUndoCheckIn, type MemberDetail } from './api'
import { buildMembership, emptyMembership, type MembershipErrors, type MembershipValue } from './memberForm'
import MembershipFields from './MembershipFields'
import PaymentPanel, { MoneyLine } from './PaymentPanel'
import PtSection from './PtSection'
import StatusBadge from './StatusBadge'

const GENDER_WORDS = { MALE: 'male', FEMALE: 'female', OTHER: 'other', UNSPECIFIED: 'prefer not to say' } as const

/** Mirrors MembershipDates.defaultStart: today, or the day after the current plan ends. */
function defaultStart(today: IsoDate, latestEnd: IsoDate | undefined): IsoDate {
  return latestEnd && latestEnd >= today ? addDays(latestEnd, 1) : today
}

/** /app/members/:id: details, plans with their money, payments, reminders and actions (PRD-002 §7, PRD-003 §7). */
export default function MemberPage() {
  const { id = '' } = useParams()
  const member = useMember(id)
  if (member.isPending) return <p className="text-text-muted">loading…</p>
  if (member.isError) return <p className="text-text-muted">this member doesn't exist.</p>
  return <MemberView member={member.data} />
}

function MemberView({ member }: { member: MemberDetail }) {
  const [params, setParams] = useSearchParams()
  const starting = params.get('renew') === '1'
  const setStarting = (on: boolean) => setParams((p) => { if (on) p.set('renew', '1'); else p.delete('renew'); return p }, { replace: true })
  const gymData = useMe().data?.gym
  const gym = { name: gymData?.name ?? '', upiId: gymData?.upiId ?? null }
  const setArchived = useSetMemberArchived(member.id)
  const remove = useRemoveMembership(member.id)
  const staffCheckIn = useStaffCheckIn(member.id)
  const undoCheckIn = useUndoCheckIn(member.id)
  const [actionError, setActionError] = useState('')
  const latest = member.memberships[0]
  const owner = useIsOwner()
  const staffId = useMe().data?.staff.id ?? ''

  const toggleArchived = () => {
    if (!member.archived && !window.confirm(`archive ${member.name}? they'll be hidden from lists and counts. you can restore them later.`)) return
    setActionError('')
    setArchived.mutate(!member.archived, { onError: (err) => setActionError(err.message) })
  }

  const removeLatest = () => {
    if (!latest || !window.confirm(`remove "${latest.planName}" (${formatDate(latest.startDate)} – ${formatDate(latest.endDate)})? use this only for a mistake.`)) return
    setActionError('')
    remove.mutate(latest.id, { onError: (err) => setActionError(err.message) })
  }

  // plan ending / ended reminder (PRD-003 §5.8): price of the same plan for renewal
  const renewReminder = latest && (member.status === 'EXPIRING' || member.status === 'EXPIRED')
    ? whatsappLink(member.phone, (member.status === 'EXPIRING' ? endingMessage : expiredMessage)({
        memberName: member.name, planName: latest.planName, gymName: gym.name, upiId: gym.upiId, endDate: latest.endDate, priceMinor: latest.priceMinor,
      }))
    : null

  return (
    <div className="flex flex-col gap-6">
      <div className="flex flex-col gap-2">
        <div className="flex flex-wrap items-center gap-3">
          <h1 className="font-display text-[28px] leading-[34px] font-semibold break-words">{member.name}</h1>
          {member.archived ? (
            <span className="rounded-full bg-surface-2 px-2.5 py-0.5 text-xs font-medium text-text-muted">archived</span>
          ) : (
            <StatusBadge status={member.status} endDate={latest?.endDate ?? null} />
          )}
        </div>
        <div className="flex flex-wrap gap-x-4">
          <a href={`tel:${member.phone}`} className="inline-flex min-h-11 items-center gap-2 text-text-muted hover:text-text tabular-nums">
            <Phone className="size-4" absoluteStrokeWidth strokeWidth={1.5} aria-hidden="true" />
            {member.phone.replace(/^\+91/, '+91 ')}
          </a>
          {renewReminder ? (
            <a href={renewReminder} target="_blank" rel="noreferrer" className="inline-flex min-h-11 items-center gap-2 text-text-muted hover:text-text">
              <MessageCircle className="size-4" absoluteStrokeWidth strokeWidth={1.5} aria-hidden="true" />
              {member.status === 'EXPIRING' ? 'remind: plan ending' : 'remind: plan ended'}
            </a>
          ) : null}
        </div>
      </div>

      <section className="flex flex-wrap items-center gap-x-4 gap-y-2 text-sm">
        <span className="tabular-nums text-text-muted">
          {member.lastVisit ? `last visit ${formatDate(member.lastVisit)}` : 'no visits yet'} · {member.visitsThisMonth} this month
        </span>
        {member.archived ? null : member.checkedInToday ? (
          <>
            <span className="text-ok">checked in today ✓</span>
            <Button variant="ghost" onClick={() => undoCheckIn.mutate(undefined, { onError: (e) => setActionError(e.message) })} loading={undoCheckIn.isPending}>
              undo
            </Button>
          </>
        ) : (
          <Button variant="secondary" onClick={() => staffCheckIn.mutate(undefined, { onError: (e) => setActionError(e.message) })} loading={staffCheckIn.isPending}>
            check in now
          </Button>
        )}
      </section>

      {/* better-layout: from xl, the plan and PT (what the desk came for) on the left, details and actions on the right.
          Below xl it is one column in the same order (DOM order = reading order). */}
      <div className="grid gap-6 xl:grid-cols-[minmax(0,2fr)_minmax(0,1fr)] xl:items-start">
        <div className="flex min-w-0 flex-col gap-6">
          <section className="flex flex-col gap-3 rounded-lg border border-transparent bg-surface p-4 shadow-border">
            <h2 className="font-display text-xl leading-7 font-semibold">latest plan</h2>
            {latest ? (
              <>
                <p className="tabular-nums">
                  {latest.planName} · {formatDate(latest.startDate)} – {formatDate(latest.endDate)}
                  {latest.startDate > gymToday() ? <span className="text-text-muted"> (starts {formatDate(latest.startDate)})</span> : null}
                </p>
                {owner ? <PaymentPanel member={member} membership={latest} gym={gym} /> : <MoneyLine m={latest} />}
              </>
            ) : (
              <p className="text-text-muted">no plan yet.</p>
            )}
            {member.archived || !owner ? null : starting ? (
              <StartPlanForm member={member} onDone={() => setStarting(false)} />
            ) : (
              <Button variant="secondary" className="self-start" onClick={() => setStarting(true)}>
                {latest ? 'renew / start a plan' : 'start a plan'}
              </Button>
            )}
          </section>

          {member.memberships.length > 1 ? (
            <section className="flex flex-col gap-3">
              <h2 className="font-display text-xl leading-7 font-semibold">history</h2>
              <ul className="flex flex-col divide-y divide-line rounded-lg border border-transparent bg-surface shadow-border">
                {member.memberships.slice(1).map((m) => (
                  <li key={m.id} className="flex flex-col gap-2 px-4 py-3">
                    <span className="flex flex-col">
                      <span className="font-medium">{m.planName}</span>
                      <span className="text-sm text-text-muted tabular-nums">
                        {formatDuration(m.durationCount, m.durationUnit)} · {formatDate(m.startDate)} – {formatDate(m.endDate)} · {formatRupees(m.priceMinor)}
                      </span>
                    </span>
                    {owner ? <PaymentPanel member={member} membership={m} gym={gym} /> : <MoneyLine m={m} />}
                  </li>
                ))}
              </ul>
            </section>
          ) : null}

          <PtSection member={member} owner={owner} staffId={staffId} />
        </div>

        <div className="flex min-w-0 flex-col gap-6">
          <section className="flex flex-col gap-2 text-sm">
            <h2 className="font-display text-xl leading-7 font-semibold">details</h2>
            <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-2">
              <dt className="text-text-muted">gender</dt>
              <dd>{member.gender ? GENDER_WORDS[member.gender] : '—'}</dd>
              <dt className="text-text-muted">date of birth</dt>
              <dd className="tabular-nums">{member.dateOfBirth ? formatDate(member.dateOfBirth, '') : '—'}</dd>
              <dt className="text-text-muted">emergency contact</dt>
              <dd className="tabular-nums">{member.emergencyPhone ?? '—'}</dd>
              <dt className="text-text-muted">notes</dt>
              <dd className="whitespace-pre-wrap">{member.notes ?? '—'}</dd>
            </dl>
          </section>

          {actionError ? (
            <p role="alert" className="text-sm text-danger">
              {actionError}
            </p>
          ) : null}
          {owner ? <div className="flex flex-wrap gap-3">
            <Link to={`/app/members/${member.id}/edit`} className="inline-flex min-h-11 items-center rounded-md border border-transparent bg-surface-2 px-4 font-medium shadow-border hover:shadow-border-hover">
              edit details
            </Link>
            {latest && latest.payments.length === 0 ? (
              <Button variant="ghost" onClick={removeLatest} loading={remove.isPending}>
                remove latest plan
              </Button>
            ) : null}
            <Button variant={member.archived ? 'ghost' : 'danger'} onClick={toggleArchived} loading={setArchived.isPending}>
              {member.archived ? 'restore member' : 'archive member'}
            </Button>
          </div> : null}
        </div>
      </div>
    </div>
  )
}

function StartPlanForm({ member, onDone }: { member: MemberDetail; onDone: () => void }) {
  const plans = usePlans()
  const start = useStartPlan(member.id)
  const latest = member.memberships[0]
  // renewing preselects the same plan if it's still on offer (PRD-003 §5.11)
  const samePlan = latest && plans.data?.some((p) => p.id === latest.planId) ? latest.planId : ''
  const [value, setValue] = useState<MembershipValue | null>(null)
  const current = value ?? emptyMembership(defaultStart(gymToday(), latest?.endDate), samePlan)
  const [errors, setErrors] = useState<MembershipErrors>({})
  const [general, setGeneral] = useState('')

  const submit = (e: FormEvent) => {
    e.preventDefault()
    setGeneral('')
    const plan = plans.data?.find((p) => p.id === current.planId)
    if (!plan) {
      setErrors({ planId: 'pick a plan' })
      return
    }
    const built = buildMembership(current, plan)
    setErrors(built.errors)
    if (!built.input) return
    start.mutate(built.input, {
      onSuccess: onDone,
      onError: (err) => {
        if (err instanceof ApiError && Object.keys(err.errors).length > 0) setErrors(err.errors)
        else setGeneral(err.message)
      },
    })
  }

  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4">
      <MembershipFields plans={plans.data ?? []} value={current} onChange={setValue} allowNone={false} errors={errors} />
      {general ? (
        <p role="alert" className="text-sm text-danger">
          {general}
        </p>
      ) : null}
      <div className="flex gap-3">
        <Button type="submit" loading={start.isPending}>
          start plan
        </Button>
        <Button variant="ghost" onClick={onDone}>
          cancel
        </Button>
      </div>
    </form>
  )
}
