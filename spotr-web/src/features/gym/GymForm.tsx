import { useState, type FormEvent, type ReactNode } from 'react'
import Button from '../../components/Button'
import TextField from '../../components/TextField'
import { isIndianMobile } from '../../lib/validation'
import { useDebouncedValue } from '../../lib/useDebouncedValue'
import { SLUG_PATTERN, useSlugAvailable, type GymInput } from './api'
import OpeningHoursEditor from './OpeningHoursEditor'
import { hoursProblem } from './openingHours'

export type GymFormValues = Required<GymInput>
type Errors = Partial<Record<keyof GymInput, string>>

type Props = {
  mode: 'setup' | 'settings'
  initial: GymFormValues
  submitLabel: string
  submitting: boolean
  serverErrors: Record<string, string>
  generalError: string
  notice?: ReactNode
  onSubmit: (values: GymInput) => void
}

/** "iron house gym!" → "iron-house-gym" */
function suggestSlug(name: string): string {
  return name
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 40)
    .replace(/-+$/, '')
}

function check(v: GymFormValues, mode: Props['mode']): Errors {
  const e: Errors = {}
  const name = v.name.trim()
  if (!name) e.name = "enter your gym's name"
  else if (name.length < 2 || name.length > 60) e.name = 'use 2 to 60 characters'
  if (mode === 'setup' && !SLUG_PATTERN.test(v.slug)) e.slug = 'use 3 to 40 lowercase letters, numbers or hyphens'
  if (!v.addressLine.trim()) e.addressLine = 'enter the street address'
  if (!v.city.trim()) e.city = 'enter the city'
  if (!/^[1-9]\d{5}$/.test(v.pincode.trim())) e.pincode = 'enter a 6-digit PIN code'
  if (v.upiId.trim() && !/^[a-zA-Z0-9._-]{2,}@[a-zA-Z]{2,}$/.test(v.upiId.trim())) e.upiId = 'enter a UPI ID like yourgym@okaxis'
  if (v.contactPhone.trim() && !isIndianMobile(v.contactPhone)) e.contactPhone = 'enter a 10-digit indian mobile number'
  const hours = hoursProblem(v.openingHours)
  if (hours) e.openingHours = hours
  return e
}

/** One form for gym setup and gym settings (PRD-001 §7). In settings the link is read-only (grill Q14). */
export default function GymForm({ mode, initial, submitLabel, submitting, serverErrors, generalError, notice, onSubmit }: Props) {
  const [values, setValues] = useState(initial)
  const [slugTouched, setSlugTouched] = useState(mode === 'settings')
  const [errors, setErrors] = useState<Errors>({})
  const shown: Errors = { ...errors, ...serverErrors }

  const debouncedSlug = useDebouncedValue(values.slug, 400)
  const availability = useSlugAvailable(debouncedSlug, mode === 'setup')
  const slugTaken = availability.data?.available === false && debouncedSlug === values.slug

  const set = (key: keyof GymFormValues) => (e: { target: { value: string } }) => {
    const value = e.target.value
    setValues((v) => {
      const next = { ...v, [key]: value }
      // The link follows the name until the owner edits the link themselves.
      if (key === 'name' && !slugTouched) next.slug = suggestSlug(value)
      return next
    })
  }

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const found = check(values, mode)
    if (mode === 'setup' && slugTaken) found.slug = 'this link is taken'
    setErrors(found)
    if (Object.keys(found).length > 0) return
    onSubmit(mode === 'setup' ? values : { ...values, slug: undefined })
  }

  const slugHelper =
    mode === 'settings' ? (
      'to change your link, contact spotr support'
    ) : !SLUG_PATTERN.test(values.slug) ? (
      "pick carefully, you can't change this later."
    ) : availability.isFetching || debouncedSlug !== values.slug ? (
      'checking…'
    ) : availability.data?.available ? (
      <>
        <span className="text-accent">available.</span> pick carefully, you can't change this later.
      </>
    ) : (
      "pick carefully, you can't change this later."
    )

  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-10">
      <Section title="your gym">
        <TextField label="gym name" value={values.name} onChange={set('name')} error={shown.name} maxLength={60} autoComplete="organization" />
        <TextField
          label="your gym's link"
          prefix="/g/"
          value={values.slug}
          readOnly={mode === 'settings'}
          onChange={(e) => {
            setSlugTouched(true)
            setValues((v) => ({ ...v, slug: e.target.value.toLowerCase() }))
          }}
          error={shown.slug ?? (slugTaken ? 'this link is taken' : undefined)}
          helper={slugHelper}
          maxLength={40}
          autoCapitalize="none"
          spellCheck={false}
        />
      </Section>

      <Section title="where">
        <TextField label="street address" value={values.addressLine} onChange={set('addressLine')} error={shown.addressLine} maxLength={120} autoComplete="address-line1" />
        <TextField label="area (optional)" value={values.area} onChange={set('area')} error={shown.area} maxLength={80} autoComplete="address-line2" />
        <div className="grid grid-cols-1 gap-5 sm:grid-cols-2">
          <TextField label="city" value={values.city} onChange={set('city')} error={shown.city} maxLength={60} autoComplete="address-level2" />
          <TextField label="PIN code" inputMode="numeric" value={values.pincode} onChange={set('pincode')} error={shown.pincode} maxLength={6} autoComplete="postal-code" />
        </div>
        <TextField
          label="gym contact number"
          type="tel"
          inputMode="numeric"
          prefix="+91"
          value={values.contactPhone}
          onChange={set('contactPhone')}
          error={shown.contactPhone}
        />
      </Section>

      <Section title="payments">
        <TextField
          label="UPI ID (optional)"
          value={values.upiId}
          onChange={set('upiId')}
          error={shown.upiId}
          placeholder="yourgym@okaxis"
          helper="fees from members go straight to this UPI ID. you can add it later."
          autoCapitalize="none"
          spellCheck={false}
          maxLength={100}
        />
      </Section>

      <Section title="timings">
        <OpeningHoursEditor
          value={values.openingHours}
          onChange={(openingHours) => setValues((v) => ({ ...v, openingHours }))}
          error={shown.openingHours}
        />
      </Section>

      <div className="flex flex-col gap-3">
        {generalError ? (
          <p role="alert" className="text-sm text-danger">
            {generalError}
          </p>
        ) : null}
        {notice}
        <Button type="submit" loading={submitting} className="sm:self-start">
          {submitLabel}
        </Button>
      </div>
    </form>
  )
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="flex flex-col gap-5">
      <h2 className="font-display text-xl leading-7 font-semibold">{title}</h2>
      {children}
    </section>
  )
}
