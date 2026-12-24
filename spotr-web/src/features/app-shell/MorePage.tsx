import { ChevronRight, LogOut, Settings } from 'lucide-react'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import Button from '../../components/Button'
import { useAuth } from '../auth/useAuth'

const icon = { className: 'size-5 shrink-0', absoluteStrokeWidth: true, strokeWidth: 1.5, 'aria-hidden': true } as const

/** "more" in the nav: settings and sign out (PRD-001 §7). */
export default function MorePage() {
  const { signOut } = useAuth()
  const navigate = useNavigate()
  const [signingOut, setSigningOut] = useState(false)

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
      <Link
        to="/app/settings/gym"
        className="flex min-h-14 items-center gap-3 rounded-lg border border-transparent bg-surface px-4 shadow-border hover:shadow-border-hover"
      >
        <Settings {...icon} />
        <span className="flex-1 font-medium">gym details</span>
        <ChevronRight {...icon} className="size-5 text-text-muted" />
      </Link>
      <Button variant="ghost" onClick={handleSignOut} loading={signingOut} className="self-start ps-3.5">
        {signingOut ? null : <LogOut {...icon} />}
        sign out of this device
      </Button>
    </div>
  )
}
