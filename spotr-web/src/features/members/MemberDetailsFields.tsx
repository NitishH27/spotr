import { useId, type ReactNode } from 'react'
import SelectField from '../../components/SelectField'
import TextField from '../../components/TextField'
import type { DetailsErrors, DetailsValue } from './memberForm'

type Props = { value: DetailsValue; onChange: (next: DetailsValue) => void; errors: DetailsErrors; children?: ReactNode }

/** Name and phone up front; optional fields under "more details" (grill Q20). `children` (the plan fields) sit between. */
export default function MemberDetailsFields({ value, onChange, errors, children }: Props) {
  const notesId = useId()
  const set = (key: keyof DetailsValue) => (e: { target: { value: string } }) => onChange({ ...value, [key]: e.target.value })
  const optionalOpen = Boolean(value.gender || value.dateOfBirth || value.emergencyPhone || value.notes ||
    errors.dateOfBirth || errors.emergencyPhone || errors.notes)

  return (
    <div className="flex flex-col gap-5">
      <TextField label="name" autoComplete="off" value={value.name} onChange={set('name')} error={errors.name} maxLength={60} />
      <TextField label="mobile number" type="tel" inputMode="numeric" prefix="+91" value={value.phone.replace(/^\+91/, '')} onChange={set('phone')} error={errors.phone} />
      {children}
      <details open={optionalOpen} className="group flex flex-col">
        <summary className="min-h-11 cursor-pointer py-2 text-sm font-medium text-text-muted">more details (optional)</summary>
        <div className="mt-3 flex flex-col gap-5">
          <SelectField label="gender" value={value.gender} onChange={set('gender')}>
            <option value="">not set</option>
            <option value="FEMALE">female</option>
            <option value="MALE">male</option>
            <option value="OTHER">other</option>
            <option value="UNSPECIFIED">prefer not to say</option>
          </SelectField>
          <TextField label="date of birth" type="date" value={value.dateOfBirth} onChange={set('dateOfBirth')} error={errors.dateOfBirth} className="[&_input]:[color-scheme:dark]" />
          <TextField label="emergency contact" type="tel" inputMode="numeric" prefix="+91" value={value.emergencyPhone.replace(/^\+91/, '')} onChange={set('emergencyPhone')} error={errors.emergencyPhone} />
          <div className="flex flex-col gap-1.5">
            <label htmlFor={notesId} className="text-sm font-medium text-text-muted">notes</label>
            <textarea
              id={notesId}
              rows={3}
              maxLength={500}
              value={value.notes}
              onChange={set('notes')}
              placeholder="knee injury, student discount…"
              className="rounded-sm border border-text-faint bg-surface-2 px-3 py-2 text-base text-text placeholder:text-text-faint"
            />
            {errors.notes ? <p className="text-sm text-danger">{errors.notes}</p> : null}
          </div>
        </div>
      </details>
    </div>
  )
}
