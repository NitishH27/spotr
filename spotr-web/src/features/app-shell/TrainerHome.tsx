import { Link } from 'react-router'
import { useMe } from '../auth/api'
import { useMyClients } from '../trainers/api'

/** A trainer's home: their PT clients with sessions left (PRD-006 Q12). No money, no gym-wide counts. */
export default function TrainerHome() {
  const me = useMe().data
  const clients = useMyClients()
  return (
    <div className="flex max-w-2xl flex-col gap-6">
      <div className="flex flex-col gap-1">
        <h1 className="font-display text-[28px] leading-[34px] font-semibold">hi {me?.staff.name.split(' ')[0]}</h1>
        <p className="text-text-muted">{me?.gym?.name}</p>
      </div>
      <section className="flex flex-col gap-3">
        <h2 className="font-display text-xl leading-7 font-semibold">my clients</h2>
        {clients.isPending ? (
          <p className="text-text-muted">loading…</p>
        ) : !clients.data || clients.data.length === 0 ? (
          <p className="text-text-muted">no PT clients yet. the owner adds them from a member's page.</p>
        ) : (
          <ul className="flex flex-col divide-y divide-line rounded-lg border border-transparent bg-surface shadow-border">
            {clients.data.map((c) => (
              <li key={c.packageId}>
                <Link to={`/app/members/${c.memberId}`} className="flex items-center justify-between gap-3 px-4 py-3 hover:bg-surface-2">
                  <span className="font-medium">{c.memberName}</span>
                  <span className="text-sm tabular-nums">
                    <span className={c.sessionsTotal - c.sessionsUsed > 0 ? 'text-ok' : 'text-text-faint'}>{c.sessionsTotal - c.sessionsUsed} left</span>
                    <span className="text-text-muted"> of {c.sessionsTotal}</span>
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}
