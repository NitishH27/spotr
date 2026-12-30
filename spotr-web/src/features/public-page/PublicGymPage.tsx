import { MessageCircle, Phone } from 'lucide-react'
import { useEffect, useState, type FormEvent } from 'react'
import { useParams } from 'react-router'
import Button from '../../components/Button'
import TextField from '../../components/TextField'
import Wordmark from '../../components/Wordmark'
import { ApiError } from '../../lib/api'
import { useBrandColours } from '../../lib/useBrandColours'
import { addDays, formatDuration, gymToday } from '../../lib/dates'
import { formatRupees } from '../../lib/money'
import { isIndianMobile } from '../../lib/validation'
import { whatsappLink } from '../../lib/whatsapp'
import { DAY_KEYS } from '../gym/api'
import { DAY_NAMES, dayKeyOf, hoursText, openNow } from '../gym/openingHours'
import { usePublicGym, useRequestTrial, type PublicGym } from './api'

const icon = { className: 'size-4', absoluteStrokeWidth: true, strokeWidth: 2, 'aria-hidden': true } as const
const pretty = (e164: string) => e164.replace(/^\+91(\d{5})(\d{5})$/, '+91 $1 $2')

/** /g/:slug: the gym's public page. No sign-in, no app nav; the gym leads and spotr sits in the footer (PRD-007 §7). */
export default function PublicGymPage() {
  const { slug = '' } = useParams()
  const gym = usePublicGym(slug)

  useEffect(() => {
    if (gym.data) document.title = `${gym.data.name} · spotr`
  }, [gym.data])

  return (
    <main className="mx-auto flex min-h-dvh w-full max-w-xl flex-col gap-8 px-4 py-8">
      {gym.isPending ? (
        <p className="text-text-muted">loading…</p>
      ) : gym.isError ? (
        <div className="flex flex-col gap-3">
          <Wordmark />
          <p className="text-text-muted">{gym.error instanceof ApiError && gym.error.status === 404 ? "there's no gym at this link." : "that didn't load. try again?"}</p>
        </div>
      ) : (
        <GymPage gym={gym.data} />
      )}
    </main>
  )
}

function GymPage({ gym }: { gym: PublicGym }) {
  useBrandColours(null, gym.colours) // the gym's brand, whoever is looking (PRD-010)
  const today = gymToday()
  const todayKey = dayKeyOf(today)
  const open = openNow(gym.openingHours)
  return (
    <>
      <header className="flex flex-col gap-2">
        <h1 className="font-display text-[34px] leading-[40px] font-semibold break-words">{gym.name}</h1>
        <p className="text-text-muted">{[gym.addressLine, gym.area, gym.city, gym.pincode].filter(Boolean).join(', ')}</p>
        <p className="flex items-center gap-2 text-sm">
          <span aria-hidden="true" className={`size-2 rounded-full ${open ? 'bg-ok' : 'bg-text-faint'}`} />
          <span className={open ? 'text-ok' : 'text-text-muted'}>{open ? 'open now' : 'closed now'}</span>
          <span className="text-text-muted tabular-nums">· today {hoursText(gym.openingHours, todayKey)}</span>
        </p>
        <div className="flex flex-wrap gap-2 pt-2">
          <a href={`tel:${gym.contactPhone}`} className="inline-flex min-h-11 items-center gap-2 rounded-md border border-transparent bg-surface-2 ps-3.5 pe-4 text-sm font-medium shadow-border">
            <Phone {...icon} />
            call
          </a>
          <a href={whatsappLink(gym.contactPhone, `hi! I saw ${gym.name} on spotr.`)} target="_blank" rel="noreferrer" className="inline-flex min-h-11 items-center gap-2 rounded-md border border-transparent bg-surface-2 ps-3.5 pe-4 text-sm font-medium shadow-border">
            <MessageCircle {...icon} />
            WhatsApp
          </a>
        </div>
      </header>

      {gym.plans.length > 0 ? (
        <section className="flex flex-col gap-3">
          <h2 className="font-display text-xl leading-7 font-semibold">plans</h2>
          <ul className="flex flex-col divide-y divide-line rounded-lg border border-transparent bg-surface shadow-border">
            {gym.plans.map((p) => (
              <li key={p.name} className="flex items-baseline justify-between gap-3 px-4 py-3">
                <span className="flex flex-col">
                  <span className="font-medium">{p.name}</span>
                  <span className="text-sm text-text-muted">{formatDuration(p.durationCount, p.durationUnit)}</span>
                </span>
                <span className="font-display text-lg font-semibold tabular-nums">{formatRupees(p.priceMinor)}</span>
              </li>
            ))}
          </ul>
        </section>
      ) : null}

      <section className="flex flex-col gap-3">
        <h2 className="font-display text-xl leading-7 font-semibold">timings</h2>
        <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-1 text-sm tabular-nums">
          {DAY_KEYS.map((k) => (
            <div key={k} className="contents">
              <dt className={k === todayKey ? 'font-medium' : 'text-text-muted'}>{DAY_NAMES[k]}</dt>
              <dd className={k === todayKey ? 'font-medium' : ''}>{hoursText(gym.openingHours, k)}</dd>
            </div>
          ))}
        </dl>
      </section>

      <TrialForm gym={gym} today={today} />

      <footer className="pt-4 text-center text-xs text-text-faint">
        made with <span className="font-display font-semibold text-text-muted">spotr.</span>
      </footer>
    </>
  )
}

function TrialForm({ gym, today }: { gym: PublicGym; today: string }) {
  const trial = useRequestTrial(gym.slug)
  const [name, setName] = useState('')
  const [phone, setPhone] = useState('')
  const [day, setDay] = useState(today)
  const [note, setNote] = useState('')
  const [website, setWebsite] = useState('') // honeypot: hidden from people, bots fill it (PRD-007 Q6)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [sentTo, setSentTo] = useState('')
  const lastDay = addDays(today, 14)

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const found: Record<string, string> = {}
    if (name.trim().length < 2) found.name = 'enter your name'
    if (!isIndianMobile(phone)) found.phone = 'enter a 10-digit indian mobile number'
    if (!day || day < today || day > lastDay) found.preferredDate = 'pick a day in the next 2 weeks'
    setErrors(found)
    if (Object.keys(found).length > 0) return
    trial.mutate({ name: name.trim(), phone, preferredDate: day, note: note.trim(), website }, {
      onSuccess: () => setSentTo(phone.replace(/\D/g, '').slice(-10)),
      onError: (err) => setErrors(err instanceof ApiError && Object.keys(err.errors).length > 0 ? err.errors : { general: err.message }),
    })
  }

  if (sentTo) {
    return (
      <section role="status" className="flex flex-col gap-2 rounded-lg border border-transparent bg-surface p-5 shadow-border">
        <h2 className="font-display text-xl leading-7 font-semibold text-accent">done!</h2>
        <p>{gym.name} will call you on <span className="tabular-nums">+91 {sentTo.slice(0, 5)} {sentTo.slice(5)}</span> to fix a time.</p>
      </section>
    )
  }

  return (
    <section className="flex flex-col gap-4 rounded-[28px] border border-transparent bg-surface p-5 shadow-border">
      <div className="flex flex-col gap-1">
        <h2 className="font-display text-xl leading-7 font-semibold">try it free</h2>
        <p className="text-sm text-text-muted">leave your number and {gym.name} will call you to fix a time.</p>
      </div>
      <form onSubmit={submit} noValidate className="flex flex-col gap-4">
        <TextField label="your name" autoComplete="name" value={name} maxLength={50} onChange={(e) => setName(e.target.value)} error={errors.name} />
        <TextField label="mobile number" type="tel" inputMode="numeric" autoComplete="tel-national" prefix="+91" value={phone} onChange={(e) => setPhone(e.target.value)} error={errors.phone} />
        <TextField label="which day?" type="date" min={today} max={lastDay} value={day} onChange={(e) => setDay(e.target.value)} error={errors.preferredDate} />
        <TextField label="anything we should know? (optional)" value={note} maxLength={200} onChange={(e) => setNote(e.target.value)} error={errors.note} helper="e.g. evenings work best" />
        <div aria-hidden="true" className="absolute -left-[9999px] size-px overflow-hidden">
          <label>
            website
            <input tabIndex={-1} autoComplete="off" value={website} onChange={(e) => setWebsite(e.target.value)} />
          </label>
        </div>
        {errors.general ? <p role="alert" className="text-sm text-danger">{errors.general}</p> : null}
        <Button type="submit" loading={trial.isPending}>book a free trial</Button>
      </form>
      <p className="text-xs text-text-faint">{pretty(gym.contactPhone)} · we only share your number with {gym.name}.</p>
    </section>
  )
}
