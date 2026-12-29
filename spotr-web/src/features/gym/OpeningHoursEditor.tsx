import { Copy, Plus, X } from 'lucide-react'
import { DAY_KEYS, type Day, type DayKey, type OpeningHours, type TimeRange } from './api'
import { DAY_NAMES } from './openingHours'

type Props = { value: OpeningHours; onChange: (next: OpeningHours) => void; error?: string }

const ICON = { className: 'size-4', absoluteStrokeWidth: true, strokeWidth: 2, 'aria-hidden': true } as const

/** Weekday rows: open/closed switch and one or two time ranges each, plus "copy monday to all days" (PRD-001 §7). */
export default function OpeningHoursEditor({ value, onChange, error }: Props) {
  const setDay = (key: DayKey, day: Day) => onChange({ ...value, [key]: day })

  const copyMondayToAll = () => {
    const mon = value.mon
    onChange(Object.fromEntries(DAY_KEYS.map((k) => [k, { open: mon.open, ranges: mon.ranges.map((r) => ({ ...r })) }])) as OpeningHours)
  }

  return (
    <div className="flex flex-col gap-3">
      <ul className="flex flex-col divide-y divide-line rounded-lg border border-transparent bg-surface shadow-border">
        {DAY_KEYS.map((key) => (
          <DayRow key={key} name={DAY_NAMES[key]} day={value[key]} onChange={(day) => setDay(key, day)} />
        ))}
      </ul>
      {error ? (
        <p className="text-sm text-danger" role="alert">
          {error}
        </p>
      ) : null}
      <button
        type="button"
        onClick={copyMondayToAll}
        className="inline-flex min-h-11 items-center gap-2 self-start rounded-md ps-3.5 pe-4 text-sm font-medium text-text-muted hover:bg-surface-2 hover:text-text"
      >
        <Copy {...ICON} />
        copy monday to all days
      </button>
    </div>
  )
}

function DayRow({ name, day, onChange }: { name: string; day: Day; onChange: (day: Day) => void }) {
  const setRange = (i: number, range: TimeRange) => onChange({ ...day, ranges: day.ranges.map((r, j) => (j === i ? range : r)) })
  const toggle = () =>
    onChange(day.open ? { open: false, ranges: [] } : { open: true, ranges: [{ from: '05:30', to: '11:00' }] })

  return (
    <li className="flex flex-col gap-3 p-3 sm:flex-row sm:items-start">
      <div className="flex min-h-11 items-center justify-between gap-3 sm:w-48">
        <span className="font-medium">{name}</span>
        <button
          type="button"
          role="switch"
          aria-checked={day.open}
          aria-label={`${name} open`}
          onClick={toggle}
          className="flex min-h-11 items-center gap-2 text-sm text-text-muted"
        >
          <span className={`relative h-6 w-10 shrink-0 rounded-full transition-colors duration-[120ms] ${day.open ? 'bg-fr' : 'bg-surface-2 shadow-border'}`}>
            <span
              className={`absolute top-1 left-0 size-4 rounded-full transition-transform duration-[120ms] ease-(--ease-enter) ${day.open ? 'translate-x-5 bg-on-fr' : 'translate-x-1 bg-text-muted'}`}
            />
          </span>
          {day.open ? 'open' : 'closed'}
        </button>
      </div>

      {day.open ? (
        <div className="flex flex-1 flex-col gap-2">
          {day.ranges.map((range, i) => (
            <div key={i} className="flex items-center gap-2">
              <TimeInput label={`${name} opens`} value={range.from} onChange={(from) => setRange(i, { ...range, from })} />
              <span className="text-text-muted" aria-hidden="true">
                –
              </span>
              <TimeInput label={`${name} closes`} value={range.to} onChange={(to) => setRange(i, { ...range, to })} />
              {i > 0 ? (
                <button
                  type="button"
                  onClick={() => onChange({ ...day, ranges: day.ranges.filter((_, j) => j !== i) })}
                  aria-label={`remove second time on ${name}`}
                  className="flex size-11 shrink-0 items-center justify-center rounded-md text-text-muted hover:bg-surface-2 hover:text-text"
                >
                  <X className="size-5" absoluteStrokeWidth strokeWidth={1.5} aria-hidden="true" />
                </button>
              ) : null}
            </div>
          ))}
          {day.ranges.length < 2 ? (
            <button
              type="button"
              onClick={() => onChange({ ...day, ranges: [...day.ranges, { from: '16:00', to: '22:00' }] })}
              className="inline-flex min-h-11 items-center gap-2 self-start rounded-md ps-3.5 pe-4 text-sm font-medium text-text-muted hover:bg-surface-2 hover:text-text"
            >
              <Plus {...ICON} />
              add a second time
            </button>
          ) : null}
        </div>
      ) : null}
    </li>
  )
}

function TimeInput({ label, value, onChange }: { label: string; value: string; onChange: (v: string) => void }) {
  return (
    <input
      type="time"
      aria-label={label}
      value={value}
      onChange={(e) => onChange(e.target.value)}
      className="min-h-11 min-w-0 flex-1 rounded-sm border border-text-faint bg-surface-2 px-3 text-base text-text tabular-nums [color-scheme:dark] sm:flex-none"
    />
  )
}
