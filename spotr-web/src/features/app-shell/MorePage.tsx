import { ChevronRight, Dumbbell, LogOut, Settings, Tag, UserPlus } from 'lucide-react'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import Button from '../../components/Button'
import { useIsOwner } from '../auth/api'
import { useAuth } from '../auth/useAuth'
import { DAY_KEYS } from '../gym/api'
import { DAY_NAMES, hoursText } from '../gym/openingHours'
import { useMyTrainer } from '../trainers/api'

const icon = { className: 'size-5 shrink-0', absoluteStrokeWidth: true, strokeWidth: 1.5, 'aria-hidden': true } as const

/** "more" in the nav: owners get plans, trainers, gym details; trainers get their shifts (PRD-006). Both: sign out. */
export default function MorePage() {
  const { signOut } = useAuth()
  const navigate = useNavigate()
  const [signingOut, setSigningOut] = useState(false)
  const owner = useIsOwner()

  const handleSignOut = async () => {
    setSigningOut(true)
    try {
      await signOut()
    } finally {
      navigate('/signin', { replace: true })
    }
  }

  return (
    <div className="flex max-w-2xl flex-col gap-6">
      <h1 className="font-display text-[28px] leading-[34px] font-semibold">more</h1>
      {owner ? (
        <>
      <Link
        to="/app/plans"
        className="flex min-h-14 items-center gap-3 rounded-lg border border-transparent bg-surface px-4 shadow-border hover:shadow-border-hover"
      >
        <Tag {...icon} />
        <span className="flex-1 font-medium">plans</span>
        <ChevronRight {...icon} className="size-5 text-text-muted" />
      </Link>
      <Link
        to="/app/settings/gym"
        className="flex min-h-14 items-center gap-3 rounded-lg border border-transparent bg-surface px-4 shadow-border hover:shadow-border-hover"
      >
        <Settings {...icon} />
        <span className="flex-1 font-medium">gym details</span>
        <ChevronRight {...icon} className="size-5 text-text-muted" />
      </Link>
      <Link
        to="/app/trainers"
        className="flex min-h-14 items-center gap-3 rounded-lg border border-transparent bg-surface px-4 shadow-border hover:shadow-border-hover"
      >
        <Dumbbell {...icon} />
        <span className="flex-1 font-medium">trainers</span>
        <ChevronRight {...icon} className="size-5 text-text-muted" />
      </Link>
      <Link
        to="/app/leads"
        className="flex min-h-14 items-center gap-3 rounded-lg border border-transparent bg-surface px-4 shadow-border hover:shadow-border-hover"
      >
        <UserPlus {...icon} />
        <span className="flex-1 font-medium">trial requests</span>
        <ChevronRight {...icon} className="size-5 text-text-muted" />
      </Link>
        </>
      ) : (
        <MyShifts />
      )}
      <Button variant="ghost" onClick={handleSignOut} loading={signingOut} className="self-start ps-3.5">
        {signingOut ? null : <LogOut {...icon} />}
        sign out of this device
      </Button>
    </div>
  )
}

/** A trainer's own weekly shifts, read-only (set by the owner, PRD-006 Q5). */
function MyShifts() {
  const me = useMyTrainer()
  const shifts = me.data?.shifts
  return (
    <section className="flex flex-col gap-2 rounded-lg border border-transparent bg-surface p-4 shadow-border">
      <h2 className="font-display text-xl leading-7 font-semibold">my shifts</h2>
      {!shifts ? (
        <p className="text-sm text-text-muted">the owner hasn't set your shifts yet.</p>
      ) : (
        <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-1 text-sm tabular-nums">
          {DAY_KEYS.map((k) => (
            <div key={k} className="contents">
              <dt className="text-text-muted">{DAY_NAMES[k]}</dt>
              <dd>{hoursText(shifts, k).replace('closed', 'off')}</dd>
            </div>
          ))}
        </dl>
      )}
    </section>
  )
}
