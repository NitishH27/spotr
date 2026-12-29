import { useQuery } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useNavigate, useParams } from 'react-router'
import Button from '../../components/Button'
import TextField from '../../components/TextField'
import Wordmark from '../../components/Wordmark'
import { ApiError } from '../../lib/api'
import { isEmail } from '../../lib/validation'
import PasswordChecklist from '../auth/PasswordChecklist'
import PasswordField from '../auth/PasswordField'
import { useAuth } from '../auth/useAuth'
import { acceptInvite, inviteInfo } from './api'

/** /join/:token: a trainer accepts an invite by choosing an email and password (PRD-006 §7). Public. */
export default function JoinPage() {
  const { token = '' } = useParams()
  const info = useQuery({ queryKey: ['invite', token], queryFn: () => inviteInfo(token), retry: false })
  const auth = useAuth()
  const navigate = useNavigate()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [busy, setBusy] = useState(false)

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    const found: Record<string, string> = {}
    if (!isEmail(email)) found.email = 'enter a valid email'
    if (password.length < 8 || password.length > 72) found.password = 'use 8 to 72 characters'
    setErrors(found)
    if (Object.keys(found).length > 0) return
    setBusy(true)
    try {
      const res = await acceptInvite({ token, email, password })
      auth.signedIn(res.accessToken)
      navigate('/app', { replace: true })
    } catch (err) {
      setErrors(err instanceof ApiError && Object.keys(err.errors).length > 0 ? err.errors : { general: err instanceof Error ? err.message : 'try again' })
    } finally {
      setBusy(false)
    }
  }

  return (
    <main className="mx-auto flex min-h-dvh w-full max-w-md flex-col justify-center gap-8 px-4 py-10">
      <Wordmark />
      {info.isPending ? (
        <p className="text-text-muted">loading…</p>
      ) : info.isError ? (
        <p className="text-text-muted">this invite link has expired or was already used. ask the gym owner for a new one.</p>
      ) : (
        <>
          <div className="flex flex-col gap-2">
            <h1 className="font-display text-[28px] leading-[34px] font-semibold">join {info.data.gymName} as a trainer</h1>
            <p className="text-text-muted">{info.data.name} · {info.data.phone.replace(/^\+91/, '+91 ')}</p>
          </div>
          <form onSubmit={submit} noValidate className="flex flex-col gap-5">
            <TextField label="email" type="email" autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} error={errors.email} />
            <div className="flex flex-col gap-3">
              <PasswordField autoComplete="new-password" value={password} onChange={(e) => setPassword(e.target.value)} error={errors.password} />
              <PasswordChecklist password={password} />
            </div>
            {errors.general ? <p role="alert" className="text-sm text-danger">{errors.general}</p> : null}
            <Button type="submit" loading={busy}>join</Button>
          </form>
        </>
      )}
    </main>
  )
}
