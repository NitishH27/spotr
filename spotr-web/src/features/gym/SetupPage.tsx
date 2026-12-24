import { useState } from 'react'
import { useNavigate } from 'react-router'
import Wordmark from '../../components/Wordmark'
import { ApiError, refreshSession } from '../../lib/api'
import { useMe } from '../auth/api'
import { useCreateGym, type GymInput } from './api'
import GymForm from './GymForm'
import { DEFAULT_HOURS } from './openingHours'

/** Shown right after sign-up, until the gym exists (PRD-001 §5.8–5.9). */
export default function SetupPage() {
  const me = useMe()
  const createGym = useCreateGym()
  const navigate = useNavigate()
  const [serverErrors, setServerErrors] = useState<Record<string, string>>({})
  const [general, setGeneral] = useState('')
  const ownerPhone = me.data?.staff.phone.replace(/^\+91/, '') ?? ''

  const submit = (input: GymInput) => {
    setServerErrors({})
    setGeneral('')
    createGym.mutate(input, {
      onSuccess: async () => {
        await refreshSession() // new access token now carries the gym id (build plan D3)
        navigate('/app', { replace: true })
      },
      onError: (err) => {
        if (err instanceof ApiError && Object.keys(err.errors).length > 0) setServerErrors(err.errors)
        else setGeneral(err.message)
      },
    })
  }

  return (
    <main className="mx-auto flex w-full max-w-2xl flex-col gap-8 px-4 py-10 md:px-6">
      <div className="flex flex-col gap-2">
        <Wordmark size="sm" />
        <h1 className="font-display text-[28px] leading-[34px] font-semibold">set up your gym</h1>
        <p className="text-text-muted">a couple of minutes, and you're in.</p>
      </div>
      <GymForm
        mode="setup"
        initial={{
          name: '',
          slug: '',
          addressLine: '',
          area: '',
          city: '',
          pincode: '',
          upiId: '',
          contactPhone: ownerPhone,
          openingHours: DEFAULT_HOURS,
        }}
        submitLabel="open my dashboard"
        submitting={createGym.isPending}
        serverErrors={serverErrors}
        generalError={general}
        onSubmit={submit}
      />
    </main>
  )
}
