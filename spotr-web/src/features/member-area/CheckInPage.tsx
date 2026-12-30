import { Check } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import Wordmark from '../../components/Wordmark'
import { ApiError } from '../../lib/api'
import { checkIn, type CheckInResult } from './api'

/**
 * /me/checkin?c=<code>: opened by scanning the gym's poster (PRD-005 §7). Checks in once on arrival and shows a
 * big ✓, "already checked in today", or why not.
 */
export default function CheckInPage() {
  const [params] = useSearchParams()
  const code = params.get('c') ?? ''
  const [result, setResult] = useState<CheckInResult | null>(null)
  const [error, setError] = useState('')
  const sent = useRef(false) // StrictMode runs effects twice in development; check in only once

  useEffect(() => {
    if (sent.current || !code) return
    sent.current = true
    checkIn(code)
      .then(setResult)
      .catch((err) => setError(err instanceof ApiError ? (err.errors.code ?? err.message) : "that didn't go through. try again?"))
  }, [code])

  return (
    <main className="mx-auto flex min-h-dvh w-full max-w-md flex-col items-center justify-center gap-6 px-4 text-center">
      <Wordmark size="sm" />
      {result ? (
        <>
          <span className="flex size-28 animate-[checkin_300ms_var(--ease-enter)] items-center justify-center rounded-full bg-fr shadow-fr text-on-fr">
            <Check className="size-14" absoluteStrokeWidth strokeWidth={3} aria-hidden="true" />
          </span>
          <h1 className="font-display text-[28px] leading-[34px] font-semibold">
            {result.alreadyCheckedIn ? 'already checked in today' : "you're checked in"}
          </h1>
          <p className="text-text-muted tabular-nums">visit {result.visitsThisMonth} this month</p>
        </>
      ) : error || !code ? (
        <h1 className="font-display text-xl leading-7 font-semibold">{error || 'scan the QR poster at your gym to check in.'}</h1>
      ) : (
        <p className="text-text-muted" role="status">checking you in…</p>
      )}
      <Link to="/me" className="min-h-11 py-2 text-sm font-medium text-accent underline-offset-4 hover:underline">
        go to my page
      </Link>
    </main>
  )
}
