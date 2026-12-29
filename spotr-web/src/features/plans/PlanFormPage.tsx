import { useState, type FormEvent } from 'react'
import { useNavigate, useParams } from 'react-router'
import Button from '../../components/Button'
import SelectField from '../../components/SelectField'
import TextField from '../../components/TextField'
import { ApiError } from '../../lib/api'
import type { DurationUnit } from '../../lib/dates'
import { parseRupees, rupeesInput } from '../../lib/money'
import { usePlans, useSavePlan, useSetPlanArchived, type Plan } from './api'

/** /app/plans/new and /app/plans/:id. Waits for the plan to load before showing the form. */
export default function PlanFormPage() {
  const { id } = useParams()
  const active = usePlans(false)
  const archived = usePlans(true)
  if (!id) return <PlanForm />
  if (active.isPending || archived.isPending) return <p className="text-text-muted">loading…</p>
  const plan = [...(active.data ?? []), ...(archived.data ?? [])].find((p) => p.id === id)
  return plan ? <PlanForm plan={plan} /> : <p className="text-text-muted">this plan doesn't exist.</p>
}

type Form = { name: string; durationCount: string; durationUnit: DurationUnit; price: string }
type Errors = Partial<Record<'name' | 'durationCount' | 'priceMinor', string>>

function check(f: Form): Errors {
  const e: Errors = {}
  const name = f.name.trim()
  if (name.length < 2 || name.length > 40) e.name = 'use 2 to 40 characters'
  const count = Number(f.durationCount)
  const max = f.durationUnit === 'MONTHS' ? 24 : 365
  if (!Number.isInteger(count) || count < 1) e.durationCount = 'at least 1'
  else if (count > max) e.durationCount = `${max} ${f.durationUnit.toLowerCase()} at most`
  const minor = parseRupees(f.price)
  if (minor === null) e.priceMinor = 'enter a price like 1200 or 1,200.50'
  else if (minor > 100_000_000) e.priceMinor = '₹10,00,000 at most'
  return e
}

function PlanForm({ plan }: { plan?: Plan }) {
  const navigate = useNavigate()
  const save = useSavePlan(plan?.id)
  const setArchived = useSetPlanArchived()
  const [form, setForm] = useState<Form>({
    name: plan?.name ?? '',
    durationCount: String(plan?.durationCount ?? 1),
    durationUnit: plan?.durationUnit ?? 'MONTHS',
    price: plan ? rupeesInput(plan.priceMinor) : '',
  })
  const [errors, setErrors] = useState<Errors>({})
  const [general, setGeneral] = useState('')
  const set = (key: keyof Form) => (e: { target: { value: string } }) => setForm((f) => ({ ...f, [key]: e.target.value }))

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const found = check(form)
    setErrors(found)
    setGeneral('')
    if (Object.keys(found).length > 0) return
    save.mutate(
      { name: form.name.trim(), durationCount: Number(form.durationCount), durationUnit: form.durationUnit, priceMinor: parseRupees(form.price) ?? 0 },
      {
        onSuccess: () => navigate('/app/plans'),
        onError: (err) => {
          if (err instanceof ApiError && Object.keys(err.errors).length > 0) setErrors(err.errors)
          else setGeneral(err.message)
        },
      },
    )
  }

  const toggleArchived = () => {
    if (!plan) return
    if (!plan.archived && !window.confirm(`archive "${plan.name}"? members already on it keep it; it just can't be picked for new ones.`)) return
    setArchived.mutate({ id: plan.id, archived: !plan.archived }, {
      onSuccess: () => navigate('/app/plans'),
      onError: (err) => setGeneral(err.message),
    })
  }

  return (
    <form onSubmit={submit} noValidate className="flex max-w-md flex-col gap-5">
      <h1 className="font-display text-[28px] leading-[34px] font-semibold">{plan ? 'edit plan' : 'add a plan'}</h1>
      <TextField label="plan name" placeholder="monthly" value={form.name} onChange={set('name')} error={errors.name} maxLength={40} />
      <div className="grid grid-cols-2 gap-3">
        <TextField label="lasts" type="number" inputMode="numeric" min={1} value={form.durationCount} onChange={set('durationCount')} error={errors.durationCount} />
        <SelectField label="unit" value={form.durationUnit} onChange={set('durationUnit')}>
          <option value="MONTHS">months</option>
          <option value="DAYS">days</option>
        </SelectField>
      </div>
      <TextField label="price" prefix="₹" inputMode="decimal" placeholder="1200" value={form.price} onChange={set('price')} error={errors.priceMinor} helper="in ₹" />
      {plan ? <p className="text-sm text-text-muted">changes apply to new memberships only.</p> : null}
      {general ? (
        <p role="alert" className="text-sm text-danger">
          {general}
        </p>
      ) : null}
      <div className="flex flex-wrap gap-3">
        <Button type="submit" loading={save.isPending}>
          {plan ? 'save changes' : 'add plan'}
        </Button>
        {plan ? (
          <Button variant={plan.archived ? 'ghost' : 'danger'} onClick={toggleArchived} loading={setArchived.isPending}>
            {plan.archived ? 'restore plan' : 'archive plan'}
          </Button>
        ) : null}
      </div>
    </form>
  )
}
