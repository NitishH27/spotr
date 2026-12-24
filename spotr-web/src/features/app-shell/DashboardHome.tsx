import { ChevronRight, Info } from 'lucide-react'
import { Link } from 'react-router'
import { useMe } from '../auth/api'

/** Dashboard home (grill Q12): gym name, public link (coming soon), UPI nudge while missing, what's next. */
export default function DashboardHome() {
  const gym = useMe().data?.gym
  if (!gym) return null // the /app guard guarantees a gym

  return (
    <div className="flex max-w-2xl flex-col gap-6">
      <div className="flex flex-col gap-2">
        <h1 className="font-display text-[28px] leading-[34px] font-semibold break-words">{gym.name}</h1>
        <p className="flex flex-wrap items-center gap-2 text-sm text-text-muted">
          <span className="break-all">
            {window.location.host}/g/{gym.slug}
          </span>
          <span className="rounded-full bg-surface-2 px-2 py-0.5 text-xs text-text-muted">page coming soon</span>
        </p>
      </div>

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

      <p className="text-text-muted">what's next: members, plans and fees are on the way.</p>
    </div>
  )
}
