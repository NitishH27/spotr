import { Check } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '../../lib/api'
import { useMe } from '../auth/api'
import { useSaveGymColours, useUpdateGym, type GymInput } from './api'
import GymForm from './GymForm'
import ColourSettings from '../../components/ColourSettings'

/** /app/settings/gym: the setup fields again, with the link read-only (PRD-001 §7, grill Q14). */
export default function GymSettingsPage() {
  const gym = useMe().data?.gym
  const updateGym = useUpdateGym()
  const saveColours = useSaveGymColours()
  const [serverErrors, setServerErrors] = useState<Record<string, string>>({})
  const [general, setGeneral] = useState('')

  if (!gym) return null // the /app guard guarantees a gym; this only satisfies the type

  const submit = (input: GymInput) => {
    setServerErrors({})
    setGeneral('')
    updateGym.mutate(input, {
      onError: (err) => {
        if (err instanceof ApiError && Object.keys(err.errors).length > 0) setServerErrors(err.errors)
        else setGeneral(err.message)
      },
    })
  }

  return (
    <div className="flex flex-col gap-8">
      <h1 className="font-display text-[28px] leading-[34px] font-semibold">gym details</h1>
      {/* better-layout: from xl the details form and the brand colours sit side by side; the colours stay in view while
          the long form scrolls. Below xl, one column in the same order. */}
      <div className="grid gap-8 xl:grid-cols-[minmax(0,1fr)_minmax(0,26rem)] xl:items-start">
        <div className="min-w-0">
          <GymForm
            mode="settings"
            initial={{
              name: gym.name,
              slug: gym.slug,
              addressLine: gym.addressLine,
              area: gym.area ?? '',
              city: gym.city,
              pincode: gym.pincode,
              upiId: gym.upiId ?? '',
              contactPhone: gym.contactPhone.replace(/^\+91/, ''),
              openingHours: gym.openingHours,
            }}
            submitLabel="save changes"
            submitting={updateGym.isPending}
            serverErrors={serverErrors}
            generalError={general}
            notice={
              updateGym.isSuccess && !updateGym.isPending ? (
                <p role="status" className="flex items-center gap-2 text-sm text-text">
                  <Check className="size-4 text-accent" absoluteStrokeWidth strokeWidth={2} aria-hidden="true" />
                  saved
                </p>
              ) : null
            }
            onSubmit={submit}
          />
        </div>
        <section className="flex min-w-0 flex-col gap-3 xl:sticky xl:top-10">
          <h2 className="font-display text-xl leading-7 font-semibold">brand colours</h2>
          <p className="text-sm text-text-muted">everyone at your gym and your public page see these. people can still pick their own under more.</p>
          <ColourSettings value={gym.colours} saving={saveColours.isPending} saved={saveColours.isSuccess}
            error={saveColours.error?.message} resetLabel="reset to default" onSave={(c) => saveColours.mutate(c)} />
        </section>
      </div>
    </div>
  )
}
