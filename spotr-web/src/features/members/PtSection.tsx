import { useState, type FormEvent } from 'react'
import Button from '../../components/Button'
import SelectField from '../../components/SelectField'
import TextField from '../../components/TextField'
import { ApiError } from '../../lib/api'
import { formatDate, gymToday } from '../../lib/dates'
import { formatRupees, parseRupees } from '../../lib/money'
import { useTrainers } from '../trainers/api'
import { useDeletePtSession, useLogPtSession, useSellPt, type MemberDetail, type PaymentMethod } from './api'

/**
 * PT packages on the member page (PRD-006 §7): sessions used/left, log a session, remove today's,
 * and (owner) sell a package paid upfront. Trainers only get buttons on their own clients' packages.
 */
export default function PtSection({ member, owner, staffId }: { member: MemberDetail; owner: boolean; staffId: string }) {
  const log = useLogPtSession()
  const remove = useDeletePtSession()
  const [selling, setSelling] = useState(false)
  const today = gymToday()
  if (!owner && member.ptPackages.length === 0) return null

  return (
    <section className="flex flex-col gap-3">
      <h2 className="font-display text-xl leading-7 font-semibold">personal training</h2>
      {member.ptPackages.length === 0 ? <p className="text-sm text-text-muted">no PT packages yet.</p> : null}
      <ul className="flex flex-col gap-3">
        {member.ptPackages.map((p) => {
          const left = p.sessionsTotal - p.sessionsUsed
          const mine = owner || p.trainerId === staffId
          return (
            <li key={p.id} className="flex flex-col gap-2 rounded-lg border border-transparent bg-surface p-4 shadow-border">
              <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
                <span className="flex flex-1 flex-col">
                  <span className="font-medium">{p.sessionsTotal} sessions with {p.trainerName}</span>
                  <span className="text-sm text-text-muted tabular-nums">
                    <span className={left > 0 ? 'text-ok' : 'text-text-faint'}>{left} left</span> · from {formatDate(p.startDate)}{owner ? ` · ${formatRupees(p.priceMinor)}` : ''}
                  </span>
                </span>
                {mine && left > 0 ? (
                  <Button variant="secondary" onClick={() => log.mutate(p.id)} loading={log.isPending && log.variables === p.id}>log session</Button>
                ) : null}
              </div>
              {p.sessions.length > 0 ? (
                <p className="flex flex-wrap gap-x-3 gap-y-1 text-xs text-text-muted tabular-nums">
                  {p.sessions.map((s) => (
                    <span key={s.id} className="inline-flex items-center gap-1">
                      {formatDate(s.sessionOn)}
                      {mine && s.sessionOn === today ? (
                        <button type="button" onClick={() => remove.mutate(s.id)} className="min-h-9 px-1 text-text-muted underline-offset-4 hover:text-danger hover:underline">remove</button>
                      ) : null}
                    </span>
                  ))}
                </p>
              ) : null}
            </li>
          )
        })}
      </ul>
      {log.error || remove.error ? <p role="alert" className="text-sm text-danger">{(log.error ?? remove.error)?.message}</p> : null}
      {owner && !member.archived ? (
        selling ? <SellForm memberId={member.id} onDone={() => setSelling(false)} /> : (
          <Button variant="secondary" className="self-start" onClick={() => setSelling(true)}>sell PT package</Button>
        )
      ) : null}
    </section>
  )
}

function SellForm({ memberId, onDone }: { memberId: string; onDone: () => void }) {
  const trainers = useTrainers()
  const sell = useSellPt(memberId)
  const [trainerId, setTrainerId] = useState('')
  const [sessions, setSessions] = useState('10')
  const [price, setPrice] = useState('')
  const [method, setMethod] = useState<PaymentMethod>('UPI')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const active = trainers.data?.trainers.filter((t) => t.active) ?? []

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const found: Record<string, string> = {}
    const count = Number(sessions)
    const minor = parseRupees(price)
    if (!trainerId) found.trainerId = 'pick a trainer'
    if (!Number.isInteger(count) || count < 1 || count > 200) found.sessions = '1 to 200'
    if (minor === null) found.priceMinor = 'enter a price like 6000'
    setErrors(found)
    if (Object.keys(found).length > 0 || minor === null) return
    sell.mutate({ trainerId, sessions: count, priceMinor: minor, method }, {
      onSuccess: onDone,
      onError: (err) => setErrors(err instanceof ApiError && Object.keys(err.errors).length > 0 ? err.errors : { general: err.message }),
    })
  }

  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4 rounded-xl border border-transparent bg-surface-2 p-4 shadow-border">
      <SelectField label="trainer" value={trainerId} onChange={(e) => setTrainerId(e.target.value)} error={errors.trainerId}
        helper={active.length === 0 ? 'no trainers yet: invite one under more → trainers.' : undefined}>
        <option value="">pick a trainer</option>
        {active.map((t) => <option key={t.id} value={t.id}>{t.name}</option>)}
      </SelectField>
      <div className="grid grid-cols-2 gap-3">
        <TextField label="sessions" type="number" inputMode="numeric" min={1} max={200} value={sessions} onChange={(e) => setSessions(e.target.value)} error={errors.sessions} />
        <TextField label="price" prefix="₹" inputMode="decimal" value={price} onChange={(e) => setPrice(e.target.value)} error={errors.priceMinor} />
      </div>
      <div className="flex gap-2" role="group" aria-label="paid by">
        {(['UPI', 'CASH'] as const).map((m) => (
          <button key={m} type="button" aria-pressed={method === m} onClick={() => setMethod(m)}
            className={`min-h-11 rounded-md px-4 text-sm font-medium ${method === m ? 'bg-fr shadow-fr text-on-fr' : 'bg-surface text-text-muted hover:text-text'}`}>
            {m === 'UPI' ? 'UPI' : 'cash'}
          </button>
        ))}
      </div>
      <p className="text-sm text-text-muted">PT is paid upfront: this records the full price as received today.</p>
      {errors.general ? <p role="alert" className="text-sm text-danger">{errors.general}</p> : null}
      <div className="flex gap-3">
        <Button type="submit" loading={sell.isPending}>sell package</Button>
        <Button variant="ghost" onClick={onDone}>cancel</Button>
      </div>
    </form>
  )
}
