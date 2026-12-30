import { Ellipsis, House, IndianRupee, ScanLine, Users, type LucideIcon } from 'lucide-react'
import { NavLink, useLocation } from 'react-router'
import { useIsOwner } from '../auth/api'

type Item = { label: string; icon: LucideIcon; to?: string; matches?: string[]; ownerOnly?: boolean }

// Sections from later PRDs have no `to`: shown disabled with a "soon" label (grill Q7).
const ITEMS: Item[] = [
  { label: 'home', icon: House, to: '/app' },
  { label: 'members', icon: Users, to: '/app/members' },
  { label: 'fees', icon: IndianRupee, to: '/app/fees', ownerOnly: true },
  { label: 'check-ins', icon: ScanLine, to: '/app/checkins' },
  { label: 'more', icon: Ellipsis, to: '/app/more', matches: ['/app/more', '/app/settings', '/app/plans', '/app/trainers', '/app/leads'] },
]

const iconProps = { className: 'size-5 shrink-0', absoluteStrokeWidth: true, 'aria-hidden': true } as const

/** The dashboard's five sections, laid out as a sidebar (≥1024px) or bottom bar (below). */
export default function NavItems({ layout }: { layout: 'sidebar' | 'bottom' }) {
  const { pathname } = useLocation()
  const owner = useIsOwner()
  const items = ITEMS.filter((i) => owner || !i.ownerOnly)   // trainers don't see fees (PRD-006 Q6)
  const sidebar = layout === 'sidebar'
  const base = sidebar
    ? 'flex min-h-11 w-full items-center gap-3 rounded-md px-3 text-base'
    : 'flex min-h-14 flex-1 flex-col items-center justify-center gap-0.5 text-xs'

  return (
    <ul className={sidebar ? 'flex flex-col gap-1' : 'flex'}>
      {items.map(({ label, icon: Icon, to, matches }) => (
        <li key={label} className={sidebar ? '' : 'flex flex-1'}>
          {to ? (
            <NavLink
              to={to}
              end={to === '/app'}
              className={({ isActive }) => {
                const active = isActive || (matches ?? []).some((m) => pathname.startsWith(m))
                return `${base} font-medium transition-colors duration-[120ms] ${
                  active ? `text-accent ${sidebar ? 'bg-surface-2' : ''}` : 'text-text-muted hover:text-text'
                }`
              }}
            >
              <Icon {...iconProps} strokeWidth={2} />
              {label}
            </NavLink>
          ) : (
            <button
              type="button"
              aria-disabled="true"
              onClick={(e) => e.preventDefault()}
              className={`${base} cursor-not-allowed text-text-faint`}
            >
              <Icon {...iconProps} strokeWidth={1.5} />
              <span className={sidebar ? 'flex flex-1 items-center justify-between' : ''}>
                {label}
                {sidebar ? (
                  <span className="rounded-full bg-surface-2 px-2 py-0.5 text-xs text-text-muted">soon</span>
                ) : (
                  <span className="sr-only"> (coming soon)</span>
                )}
              </span>
              {sidebar ? null : <span className="text-[10px] leading-3 text-text-muted" aria-hidden="true">soon</span>}
            </button>
          )}
        </li>
      ))}
    </ul>
  )
}
