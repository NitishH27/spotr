import { useEffect, useState, type FormEvent } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import Button from '../../components/Button'
import TextField from '../../components/TextField'
import Wordmark from '../../components/Wordmark'
import { ApiError } from '../../lib/api'
import { isIndianMobile } from '../../lib/validation'
import { requestCode, verifyCode, type GymChoices } from './api'
import { useMemberAuth } from './useMemberAuth'

type Step = 'phone' | 'code' | 'gym'

/** /me/signin: number → 6-digit code → (if the number is at several gyms) pick one (PRD-004 §7). */
export default function MemberSignInPage() {
  const { signedIn } = useMemberAuth()
  const navigate = useNavigate()
  const [params] = useSearchParams()
  // only ever return to a member page (never an outside address someone put in the link)
  const next = params.get('next')?.startsWith('/me/') ? (params.get('next') as string) : '/me'
  const [step, setStep] = useState<Step>('phone')
  const [phone, setPhone] = useState('')
  const [code, setCode] = useState('')
  const [choices, setChoices] = useState<GymChoices['choices']>([])
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [resendIn, setResendIn] = useState(0)

  // counts down the 30 seconds before "resend" works (the API refuses sooner anyway)
  useEffect(() => {
    if (resendIn <= 0) return
    const t = setTimeout(() => setResendIn((s) => s - 1), 1000)
    return () => clearTimeout(t)
  }, [resendIn])

  const send = async () => {
    setError('')
    if (!isIndianMobile(phone)) {
      setError('enter a 10-digit indian mobile number')
      return
    }
    setBusy(true)
    try {
      await requestCode(phone)
      setStep('code')
      setCode('')
      setResendIn(30)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "that didn't go through. try again?")
    } finally {
      setBusy(false)
    }
  }

  const verify = async (memberId?: string) => {
    setError('')
    setBusy(true)
    try {
      const result = await verifyCode(phone, code, memberId)
      if ('choices' in result) {
        setChoices(result.choices)
        setStep('gym')
      } else {
        signedIn(result.accessToken)
        navigate(next, { replace: true })
      }
    } catch (err) {
      setError(err instanceof ApiError ? (err.errors.code ?? err.message) : "that didn't go through. try again?")
    } finally {
      setBusy(false)
    }
  }

  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (step === 'phone') void send()
    else if (step === 'code') {
      if (!/^\d{6}$/.test(code)) setError('the code has 6 digits')
      else void verify()
    }
  }

  return (
    <main className="mx-auto flex min-h-dvh w-full max-w-md flex-col justify-center gap-8 px-4 py-10">
      <div className="flex flex-col gap-2">
        <Wordmark />
        <h1 className="font-display text-[28px] leading-[34px] font-semibold">
          {step === 'gym' ? 'which gym?' : 'check your plan'}
        </h1>
        {step === 'code' ? <p className="text-text-muted">we sent a 6-digit code to +91 {phone.replace(/\D/g, '').slice(-10)}.</p> : null}
      </div>

      {step === 'gym' ? (
        <ul className="flex flex-col gap-3">
          {choices.map((c) => (
            <li key={c.memberId}>
              <Button variant="secondary" className="w-full justify-start" loading={busy} onClick={() => verify(c.memberId)}>
                {c.gymName}
              </Button>
            </li>
          ))}
        </ul>
      ) : (
        <form onSubmit={submit} noValidate className="flex flex-col gap-5">
          {step === 'phone' ? (
            <TextField label="mobile number" type="tel" inputMode="numeric" autoComplete="tel-national" prefix="+91" value={phone} onChange={(e) => setPhone(e.target.value)} />
          ) : (
            <TextField
              label="code"
              inputMode="numeric"
              autoComplete="one-time-code"
              maxLength={6}
              value={code}
              onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))}
              className="[&_input]:tracking-[0.3em] [&_input]:tabular-nums"
            />
          )}
          {error ? (
            <p role="alert" className="text-sm text-danger">
              {error}
            </p>
          ) : null}
          <Button type="submit" loading={busy}>
            {step === 'phone' ? 'send code' : 'sign in'}
          </Button>
          {step === 'code' ? (
            <div className="flex flex-wrap justify-between gap-2 text-sm">
              <button type="button" disabled={resendIn > 0 || busy} onClick={() => void send()} className="min-h-11 text-text-muted enabled:hover:text-text disabled:opacity-60">
                {resendIn > 0 ? `resend in ${resendIn}s` : 'resend code'}
              </button>
              <button type="button" onClick={() => { setStep('phone'); setError('') }} className="min-h-11 text-text-muted hover:text-text">
                use another number
              </button>
            </div>
          ) : null}
        </form>
      )}
    </main>
  )
}
