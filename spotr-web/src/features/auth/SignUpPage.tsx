import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import Button from '../../components/Button'
import TextField from '../../components/TextField'
import { ApiError } from '../../lib/api'
import { isEmail, isIndianMobile } from '../../lib/validation'
import { useSignup, type SignupInput } from './api'
import AuthLayout from './AuthLayout'
import PasswordChecklist from './PasswordChecklist'
import PasswordField from './PasswordField'
import { useAuth } from './useAuth'

type Errors = Partial<Record<keyof SignupInput, string>>

function check(f: SignupInput): Errors {
  const e: Errors = {}
  if (!f.name.trim()) e.name = 'enter your name'
  else if (f.name.trim().length > 50) e.name = '50 characters at most'
  if (!f.email.trim()) e.email = 'enter your email'
  else if (!isEmail(f.email)) e.email = 'enter a valid email'
  if (!f.phone.trim()) e.phone = 'enter your mobile number'
  else if (!isIndianMobile(f.phone)) e.phone = 'enter a 10-digit indian mobile number'
  if (f.password.length < 8 || f.password.length > 72) e.password = 'use 8 to 72 characters'
  return e
}

export default function SignUpPage() {
  const [form, setForm] = useState<SignupInput>({ name: '', email: '', phone: '', password: '' })
  const [errors, setErrors] = useState<Errors>({})
  const [general, setGeneral] = useState('')
  const signup = useSignup()
  const auth = useAuth()
  const navigate = useNavigate()

  const set = (key: keyof SignupInput) => (e: { target: { value: string } }) =>
    setForm((f) => ({ ...f, [key]: e.target.value }))

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const found = check(form)
    setErrors(found)
    setGeneral('')
    if (Object.keys(found).length > 0) return
    signup.mutate(form, {
      onSuccess: (res) => {
        auth.signedIn(res.accessToken)
        navigate('/setup', { replace: true })
      },
      onError: (err) => {
        if (err instanceof ApiError && Object.keys(err.errors).length > 0) setErrors(err.errors)
        else setGeneral(err.message)
      },
    })
  }

  return (
    <AuthLayout title="set up your gym on spotr">
      <form onSubmit={submit} noValidate className="flex flex-col gap-5">
        <TextField label="your name" autoComplete="name" value={form.name} onChange={set('name')} error={errors.name} maxLength={50} />
        <TextField label="email" type="email" autoComplete="email" value={form.email} onChange={set('email')} error={errors.email} />
        <TextField
          label="mobile number"
          type="tel"
          inputMode="numeric"
          autoComplete="tel-national"
          prefix="+91"
          value={form.phone}
          onChange={set('phone')}
          error={errors.phone}
          helper="for your account details. you sign in with your email."
        />
        <div className="flex flex-col gap-3">
          <PasswordField autoComplete="new-password" value={form.password} onChange={set('password')} error={errors.password} />
          <PasswordChecklist password={form.password} />
        </div>
        {general ? (
          <p role="alert" className="text-sm text-danger">
            {general}
          </p>
        ) : null}
        <Button type="submit" loading={signup.isPending}>
          next
        </Button>
        <p className="text-center text-sm text-text-muted">
          already on spotr?{' '}
          <Link to="/signin" className="font-medium text-accent underline-offset-4 hover:underline">
            sign in
          </Link>
        </p>
      </form>
    </AuthLayout>
  )
}
