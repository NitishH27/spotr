import SelectField from '../../components/SelectField'
import TextField from '../../components/TextField'
import { formatDate, membershipEnd } from '../../lib/dates'
import { formatRupees } from '../../lib/money'
import type { Plan } from '../plans/api'
import { totalDue, type MembershipErrors, type MembershipValue } from './memberForm'

type Props = {
  plans: Plan[]
  value: MembershipValue
  onChange: (next: MembershipValue) => void
  /** "add member" offers "no plan for now" (PRD-002 Q1); "start a plan" doesn't. */
  allowNone: boolean
  errors: MembershipErrors
}

/**
 * Plan + start date + optional joining fee / discount + "payment now" (PRD-003 Q5, Q6, Q20), with a live
 * "ends … · ₹… due" line. Shared by add member and start a plan (PRD-002 D6).
 */
export default function MembershipFields({ plans, value, onChange, allowNone, errors }: Props) {
  const plan = plans.find((p) => p.id === value.planId)
  const set = (key: keyof MembershipValue) => (e: { target: { value: string } }) => onChange({ ...value, [key]: e.target.value })
  const due = plan ? totalDue(plan, value) : null

  return (
    <div className="flex flex-col gap-5">
      <SelectField
        label="plan"
        value={value.planId}
        onChange={set('planId')}
        error={errors.planId}
        helper={plans.length === 0 ? 'no plans yet: add one under more → plans.' : undefined}
      >
        {allowNone ? <option value="">no plan for now</option> : <option value="">pick a plan</option>}
        {plans.map((p) => (
          <option key={p.id} value={p.id}>
            {p.name} · {formatRupees(p.priceMinor)}
          </option>
        ))}
      </SelectField>
      {plan ? (
        <>
          <TextField
            label="starts on"
            type="date"
            value={value.startDate}
            onChange={set('startDate')}
            error={errors.startDate}
            helper={
              value.startDate ? (
                <span className="tabular-nums">
                  ends {formatDate(membershipEnd(value.startDate, plan.durationCount, plan.durationUnit))}
                  {due !== null ? ` · ${formatRupees(due)} due` : ''}
                </span>
              ) : undefined
            }
            className="[&_input]:[color-scheme:dark]"
          />
          <details open={Boolean(value.joiningFee || value.discount || errors.joiningFeeMinor || errors.discountMinor)}>
            <summary className="min-h-11 cursor-pointer py-2 text-sm font-medium text-text-muted">add joining fee or discount</summary>
            <div className="mt-3 grid grid-cols-2 gap-3">
              <TextField label="joining fee" prefix="₹" inputMode="decimal" placeholder="0" value={value.joiningFee} onChange={set('joiningFee')} error={errors.joiningFeeMinor} />
              <TextField label="discount" prefix="₹" inputMode="decimal" placeholder="0" value={value.discount} onChange={set('discount')} error={errors.discountMinor} />
            </div>
          </details>
          <fieldset className="flex flex-col gap-3">
            <legend className="mb-1.5 text-sm font-medium text-text-muted">payment now</legend>
            <div className="flex flex-wrap gap-2">
              {([['UPI', 'UPI'], ['CASH', 'cash']] as const).map(([method, label]) => (
                <button
                  key={method}
                  type="button"
                  aria-pressed={value.payNow && value.payMethod === method}
                  onClick={() => onChange({ ...value, payNow: true, payMethod: method })}
                  className={`min-h-11 rounded-md px-4 text-sm font-medium ${value.payNow && value.payMethod === method ? 'bg-fr text-on-fr' : 'bg-surface-2 text-text-muted hover:text-text'}`}
                >
                  {label}
                </button>
              ))}
              <button
                type="button"
                aria-pressed={!value.payNow}
                onClick={() => onChange({ ...value, payNow: false })}
                className={`min-h-11 rounded-md px-4 text-sm font-medium ${!value.payNow ? 'bg-fr text-on-fr' : 'bg-surface-2 text-text-muted hover:text-text'}`}
              >
                not paid yet
              </button>
            </div>
            {value.payNow ? (
              <TextField
                label="amount received"
                prefix="₹"
                inputMode="decimal"
                placeholder={due !== null ? String(due / 100) : ''}
                value={value.payAmount}
                onChange={set('payAmount')}
                error={errors.amountMinor ?? errors.paidOn}
                helper="leave empty for the full amount. part payments are fine."
              />
            ) : null}
          </fieldset>
        </>
      ) : null}
    </div>
  )
}
