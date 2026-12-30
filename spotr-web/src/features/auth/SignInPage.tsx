import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import Button from '../../components/Button'
import TextField from '../../components/TextField'
import { ApiError } from '../../lib/api'
import { useSignin, type SigninInput } from './api'
import AuthLayout from './AuthLayout'
import PasswordField from './PasswordField'
import { useAuth } from './useAuth'

type Errors = Partial<Record<keyof SigninInput, string>>

export default function SignInPage() {
  const [form, setForm] = useState<SigninInput>({ email: '', password: '' })
  const [errors, setErrors] = useState<Errors>({})
  const [general, setGeneral] = useState('')
  const signin = useSignin()
  const auth = useAuth()
  const navigate = useNavigate()

  const set = (key: keyof SigninInput) => (e: { target: { value: string } }) =>
    setForm((f) => ({ ...f, [key]: e.target.value }))

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const found: Errors = {}
    if (!form.email.trim()) found.email = 'enter your email'
    if (!form.password) found.password = 'enter your password'
    setErrors(found)
    setGeneral('')
    if (Object.keys(found).length > 0) return
    signin.mutate(form, {
      onSuccess: (res) => {
        auth.signedIn(res.accessToken)
        navigate('/app', { replace: true })
      },
      // Wrong email and wrong password get the same message on purpose (PRD-001 §5.5).
      onError: (err) => setGeneral(err instanceof ApiError ? err.message : "that didn't go through. try again?"),
    })
  }

  return (
    <AuthLayout title="welcome back">
      <form onSubmit={submit} noValidate className="flex flex-col gap-5">
        <TextField label="email" type="email" autoComplete="email" value={form.email} onChange={set('email')} error={errors.email} />
        <PasswordField autoComplete="current-password" value={form.password} onChange={set('password')} error={errors.password} />
        {general ? (
          <p role="alert" className="text-sm text-danger">
            {general}
          </p>
        ) : null}
        <Button type="submit" loading={signin.isPending}>
          sign in
        </Button>
        <p className="text-center text-sm text-text-muted">
          new to spotr?{' '}
          <Link to="/signup" className="font-medium text-accent underline-offset-4 hover:underline">
            set up your gym
          </Link>
        </p>
      </form>
    </AuthLayout>
  )
}
