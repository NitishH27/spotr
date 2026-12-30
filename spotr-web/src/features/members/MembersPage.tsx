import { Plus, Search } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import Button from '../../components/Button'
import { formatDate } from '../../lib/dates'
import { useDebouncedValue } from '../../lib/useDebouncedValue'
import { useIsOwner } from '../auth/api'
import { useMembers, type StatusFilter } from './api'
import StatusBadge from './StatusBadge'

const CHIPS: { label: string; value: StatusFilter }[] = [
  { label: 'all', value: '' },
  { label: 'active', value: 'ACTIVE' },
  { label: 'expiring', value: 'EXPIRING' },
  { label: 'expired', value: 'EXPIRED' },
  { label: 'no plan', value: 'NO_PLAN' },
  { label: 'archived', value: 'ARCHIVED' },
]

const ROW_GRID = 'md:grid md:grid-cols-[2fr_1.5fr_1.5fr_1fr_1.6fr] md:items-center md:gap-4'

/** /app/members: search, status chips and sort live in the URL, so the dashboard counts can link straight to a filter. */
export default function MembersPage() {
  const [params, setParams] = useSearchParams()
  const owner = useIsOwner()
  const status = (params.get('status') ?? '') as StatusFilter
  const sort = params.get('sort') === 'endDate' ? 'endDate' : 'name'
  const [search, setSearch] = useState(params.get('q') ?? '')
  const q = useDebouncedValue(search.trim(), 300)

  // keep the typed search in the URL once typing pauses (replace: no history entry per keystroke)
  useEffect(() => {
    setParams((p) => {
      if (q) p.set('q', q)
      else p.delete('q')
      return p
    }, { replace: true })
  }, [q, setParams])

  const update = (key: string, value: string) =>
    setParams((p) => {
      if (value) p.set(key, value)
      else p.delete(key)
      return p
    }, { replace: true })

  const members = useMembers({ q, status, sort })
  const rows = members.data?.pages.flatMap((p) => p.items) ?? []
  const total = members.data?.pages[0]?.total ?? 0

  return (
    <div className="flex flex-col gap-5">
      <div className="flex items-center justify-between gap-4">
        <h1 className="font-display text-[28px] leading-[34px] font-semibold">members</h1>
        {owner ? <Link to="/app/members/new" className="inline-flex min-h-11 items-center gap-2 rounded-md bg-fr shadow-fr ps-3.5 pe-4 font-semibold text-on-fr hover:brightness-95">
          <Plus className="size-5" absoluteStrokeWidth strokeWidth={2} aria-hidden="true" />
          add member
        </Link> : null}
      </div>

      <div className="flex min-h-11 items-center rounded-sm border border-text-faint bg-surface-2 focus-within:outline-2 focus-within:outline-offset-2 focus-within:outline-accent">
        <Search className="ms-3 size-5 text-text-muted" absoluteStrokeWidth strokeWidth={1.5} aria-hidden="true" />
        <input
          type="search"
          aria-label="search name or phone"
          placeholder="search name or phone"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          className="min-w-0 flex-1 bg-transparent px-3 py-2 text-base text-text outline-none placeholder:text-text-faint"
        />
      </div>

      <div className="flex flex-wrap items-center gap-2">
        {CHIPS.map((chip) => (
          <button
            key={chip.label}
            type="button"
            aria-pressed={status === chip.value}
            onClick={() => update('status', chip.value)}
            className={`min-h-9 rounded-full px-3.5 text-sm font-medium ${status === chip.value ? 'bg-fr shadow-fr text-on-fr' : 'bg-surface-2 text-text-muted hover:text-text'}`}
          >
            {chip.label}
          </button>
        ))}
        <label className="ms-auto flex items-center gap-2 text-sm text-text-muted">
          sort
          <select
            value={sort}
            onChange={(e) => update('sort', e.target.value === 'endDate' ? 'endDate' : '')}
            className="min-h-9 rounded-sm border border-text-faint bg-surface-2 px-2 text-sm text-text"
          >
            <option value="name">name</option>
            <option value="endDate">ends soonest</option>
          </select>
        </label>
      </div>

      {members.isPending ? (
        <p className="text-text-muted">loading…</p>
      ) : members.isError ? (
        <p className="text-danger">that didn't go through. try again?</p>
      ) : rows.length === 0 ? (
        q ? (
          <p className="text-text-muted">no one matches "{q}".</p>
        ) : status ? (
          <p className="text-text-muted">no members here.</p>
        ) : (
          <p className="text-text-muted">no members yet. add your first one.</p>
        )
      ) : (
        <div className="flex flex-col gap-3">
          <p className="text-sm text-text-muted tabular-nums">
            {rows.length < total ? `showing ${rows.length} of ${total}` : `${total} ${total === 1 ? 'member' : 'members'}`}
          </p>
          <div className={`hidden px-4 text-xs font-medium text-text-faint ${ROW_GRID}`} aria-hidden="true">
            <span>name</span>
            <span>phone</span>
            <span>plan</span>
            <span>ends</span>
            <span>status</span>
          </div>
          <ul className="flex flex-col divide-y divide-line rounded-lg border border-transparent bg-surface shadow-border">
            {rows.map((m) => (
              <li key={m.id}>
                <Link to={`/app/members/${m.id}`} className={`flex flex-col gap-1 px-4 py-3 hover:bg-surface-2 ${ROW_GRID}`}>
                  <span className="flex items-center justify-between gap-3">
                    <span className="font-medium">{m.name}</span>
                    <span className="md:hidden">
                      <StatusBadge status={m.status} endDate={m.endDate} />
                    </span>
                  </span>
                  <span className="text-sm text-text-muted tabular-nums">{m.phone.replace(/^\+91/, '+91 ')}</span>
                  <span className="text-sm text-text-muted">
                    {m.planName ?? '—'}
                    {m.endDate ? <span className="md:hidden"> · ends {formatDate(m.endDate)}</span> : null}
                  </span>
                  <span className="hidden text-sm text-text-muted tabular-nums md:block">{m.endDate ? formatDate(m.endDate) : '—'}</span>
                  <span className="hidden md:block">
                    <StatusBadge status={m.status} endDate={m.endDate} />
                  </span>
                </Link>
              </li>
            ))}
          </ul>
          {members.hasNextPage ? (
            <Button variant="secondary" onClick={() => members.fetchNextPage()} loading={members.isFetchingNextPage} className="self-center">
              load more
            </Button>
          ) : null}
        </div>
      )}
    </div>
  )
}
