import { ChevronRight, Plus } from 'lucide-react'
import { Link } from 'react-router'
import Button from '../../components/Button'
import { ApiError } from '../../lib/api'
import { formatDuration } from '../../lib/dates'
import { formatRupees } from '../../lib/money'
import { usePlans, useSetPlanArchived, type Plan } from './api'

/** /app/plans: the gym's plans; archived ones tucked away with "restore" (PRD-002 §7). */
export default function PlansPage() {
  const active = usePlans(false)
  const archived = usePlans(true)
  const setArchived = useSetPlanArchived()

  return (
    <div className="flex flex-col gap-6">
      <div className="flex items-center justify-between gap-4">
        <h1 className="font-display text-[28px] leading-[34px] font-semibold">plans</h1>
        <Link
          to="/app/plans/new"
          className="inline-flex min-h-11 items-center gap-2 rounded-md bg-fr shadow-fr ps-3.5 pe-4 font-semibold text-on-fr hover:brightness-95"
        >
          <Plus className="size-5" absoluteStrokeWidth strokeWidth={2} aria-hidden="true" />
          add plan
        </Link>
      </div>

      {active.isPending ? (
        <p className="text-text-muted">loading…</p>
      ) : active.isError ? (
        <p className="text-danger">that didn't go through. try again?</p>
      ) : active.data.length === 0 ? (
        <p className="text-text-muted">no plans yet. add your first one, like "monthly".</p>
      ) : (
        <ul className="grid grid-cols-[repeat(auto-fill,minmax(min(100%,18rem),1fr))] gap-3">
          {active.data.map((plan) => (
            <li key={plan.id}>
              <Link to={`/app/plans/${plan.id}`} className="flex h-full min-h-14 items-center gap-3 rounded-lg border border-transparent bg-surface shadow-border px-4 py-3 hover:shadow-border-hover">
                <PlanSummary plan={plan} />
                <ChevronRight className="size-5 text-text-muted" absoluteStrokeWidth strokeWidth={1.5} aria-hidden="true" />
              </Link>
            </li>
          ))}
        </ul>
      )}

      {archived.data && archived.data.length > 0 ? (
        <details className="group">
          <summary className="min-h-11 cursor-pointer py-2 text-sm font-medium text-text-muted">
            archived plans ({archived.data.length})
          </summary>
          <ul className="mt-2 grid grid-cols-[repeat(auto-fill,minmax(min(100%,18rem),1fr))] gap-3">
            {archived.data.map((plan) => (
              <li key={plan.id} className="flex min-h-14 items-center gap-3 rounded-lg border border-transparent bg-surface shadow-border px-4 py-3">
                <PlanSummary plan={plan} />
                <Button
                  variant="secondary"
                  loading={setArchived.isPending && setArchived.variables?.id === plan.id}
                  onClick={() => setArchived.mutate({ id: plan.id, archived: false })}
                >
                  restore
                </Button>
              </li>
            ))}
          </ul>
          {setArchived.error instanceof ApiError ? (
            <p role="alert" className="mt-2 text-sm text-danger">
              {setArchived.error.message}
            </p>
          ) : null}
        </details>
      ) : null}
    </div>
  )
}

function PlanSummary({ plan }: { plan: Plan }) {
  return (
    <span className="flex flex-1 flex-col">
      <span className="font-medium">{plan.name}</span>
      <span className="text-sm text-text-muted tabular-nums">
        {formatDuration(plan.durationCount, plan.durationUnit)} · {formatRupees(plan.priceMinor)}
      </span>
    </span>
  )
}
