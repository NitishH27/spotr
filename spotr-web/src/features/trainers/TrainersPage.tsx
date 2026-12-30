import { Copy, MessageCircle, Plus } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import Button from '../../components/Button'
import TextField from '../../components/TextField'
import { ApiError } from '../../lib/api'
import { isIndianMobile } from '../../lib/validation'
import { whatsappLink } from '../../lib/whatsapp'
import { useMe } from '../auth/api'
import type { OpeningHours } from '../gym/api'
import OpeningHoursEditor from '../gym/OpeningHoursEditor'
import { DEFAULT_HOURS, hoursProblem } from '../gym/openingHours'
import { useInviteTrainer, useSetShifts, useSetTrainerActive, useTrainers, type Trainer } from './api'

const icon = { className: 'size-4', absoluteStrokeWidth: true, strokeWidth: 2, 'aria-hidden': true } as const

/** /app/trainers (owner): invite, turn off/on, shifts (PRD-006 §7). */
export default function TrainersPage() {
  const trainers = useTrainers()
  const [inviting, setInviting] = useState(false)

  return (
    <div className="flex flex-col gap-6">
      <div className="flex items-center justify-between gap-4">
        <h1 className="font-display text-[28px] leading-[34px] font-semibold">trainers</h1>
        {inviting ? null : (
          <Button className="ps-3.5" onClick={() => setInviting(true)}>
            <Plus {...icon} />
            invite trainer
          </Button>
        )}
      </div>
      {inviting ? <InviteForm onClose={() => setInviting(false)} /> : null}

      {trainers.isPending ? (
        <p className="text-text-muted">loading…</p>
      ) : trainers.isError ? (
        <p className="text-danger">that didn't go through. try again?</p>
      ) : (
        <>
          {trainers.data.trainers.length === 0 ? <p className="text-text-muted">no trainers yet. invite your first one.</p> : null}
          <ul className="grid grid-cols-[repeat(auto-fill,minmax(min(100%,34rem),1fr))] items-start gap-3">
            {trainers.data.trainers.map((t) => (
              <TrainerRow key={t.id} trainer={t} />
            ))}
          </ul>
          {trainers.data.invites.length > 0 ? (
            <section className="flex flex-col gap-2">
              <h2 className="text-sm font-medium text-text-muted">waiting to join</h2>
              <ul className="flex flex-col gap-1 text-sm text-text-muted">
                {trainers.data.invites.map((i) => (
                  <li key={i.id}>{i.name} · {i.phone.replace(/^\+91/, '+91 ')}</li>
                ))}
              </ul>
            </section>
          ) : null}
        </>
      )}
    </div>
  )
}

function InviteForm({ onClose }: { onClose: () => void }) {
  const invite = useInviteTrainer()
  const gymName = useMe().data?.gym?.name ?? ''
  const [name, setName] = useState('')
  const [phone, setPhone] = useState('')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [link, setLink] = useState('')

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const found: Record<string, string> = {}
    if (!name.trim()) found.name = "enter the trainer's name"
    if (!isIndianMobile(phone)) found.phone = 'enter a 10-digit indian mobile number'
    setErrors(found)
    if (Object.keys(found).length > 0) return
    invite.mutate({ name: name.trim(), phone }, {
      onSuccess: (res) => setLink(`${window.location.origin}/join/${res.token}`),
      onError: (err) => setErrors(err instanceof ApiError && Object.keys(err.errors).length > 0 ? err.errors : { general: err.message }),
    })
  }

  if (link) {
    const text = `hi ${name.trim().split(/\s+/)[0]}, join ${gymName} on spotr as a trainer: ${link}`
    return (
      <section className="flex flex-col gap-3 rounded-lg border border-transparent bg-surface p-4 shadow-border">
        <p className="font-medium">invite link for {name.trim()} (works once, for 7 days)</p>
        <p className="break-all rounded-sm bg-surface-2 p-3 text-sm text-text-muted">{link}</p>
        <div className="flex flex-wrap gap-2">
          <a href={whatsappLink(phone.replace(/\D/g, '').slice(-10).replace(/^/, '+91'), text)} target="_blank" rel="noreferrer" className="inline-flex min-h-11 items-center gap-2 rounded-md bg-fr shadow-fr ps-3.5 pe-4 font-semibold text-on-fr">
            <MessageCircle {...icon} />
            send on WhatsApp
          </a>
          <Button variant="secondary" className="ps-3.5" onClick={() => navigator.clipboard?.writeText(link)}>
            <Copy {...icon} />
            copy
          </Button>
          <Button variant="ghost" onClick={onClose}>done</Button>
        </div>
      </section>
    )
  }

  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4 rounded-xl border border-transparent bg-surface p-4 shadow-border">
      <TextField label="trainer's name" value={name} maxLength={50} onChange={(e) => setName(e.target.value)} error={errors.name} />
      <TextField label="mobile number" type="tel" inputMode="numeric" prefix="+91" value={phone} onChange={(e) => setPhone(e.target.value)} error={errors.phone} />
      {errors.general ? <p role="alert" className="text-sm text-danger">{errors.general}</p> : null}
      <div className="flex gap-3">
        <Button type="submit" loading={invite.isPending}>create invite link</Button>
        <Button variant="ghost" onClick={onClose}>cancel</Button>
      </div>
    </form>
  )
}

function TrainerRow({ trainer }: { trainer: Trainer }) {
  const setActive = useSetTrainerActive()
  const setShifts = useSetShifts()
  const [editing, setEditing] = useState(false)
  const [hours, setHours] = useState<OpeningHours>(trainer.shifts ?? DEFAULT_HOURS)
  const [error, setError] = useState('')

  const toggle = () => {
    if (trainer.active && !window.confirm(`turn off ${trainer.name}? they won't be able to sign in until you turn them back on.`)) return
    setActive.mutate({ id: trainer.id, active: !trainer.active })
  }

  const saveShifts = () => {
    const problem = hoursProblem(hours)
    if (problem) {
      setError(problem)
      return
    }
    setShifts.mutate({ id: trainer.id, shifts: hours }, { onSuccess: () => setEditing(false), onError: (e) => setError(e.message) })
  }

  return (
    <li className="flex flex-col gap-3 rounded-lg border border-transparent bg-surface p-4 shadow-border">
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
        <span className="flex flex-1 flex-col">
          <span className="font-medium">
            {trainer.name} {trainer.active ? null : <span className="ms-1 rounded-full bg-surface-2 px-2 py-0.5 text-xs text-text-muted">off</span>}
          </span>
          <span className="text-sm text-text-muted">{trainer.phone.replace(/^\+91/, '+91 ')} · {trainer.email}</span>
        </span>
        <Button variant="secondary" onClick={() => setEditing(!editing)}>shifts</Button>
        <Button variant={trainer.active ? 'danger' : 'ghost'} onClick={toggle} loading={setActive.isPending}>
          {trainer.active ? 'turn off' : 'turn on'}
        </Button>
      </div>
      {editing ? (
        <div className="flex flex-col gap-3">
          <OpeningHoursEditor value={hours} onChange={setHours} error={error} />
          <Button className="self-start" onClick={saveShifts} loading={setShifts.isPending}>save shifts</Button>
        </div>
      ) : null}
    </li>
  )
}
