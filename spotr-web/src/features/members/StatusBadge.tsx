import { statusLabel, type IsoDate, type MemberStatus } from '../../lib/dates'

const COLOURS: Record<MemberStatus, string> = {
  ACTIVE: 'text-ok',
  EXPIRING: 'text-warn',
  EXPIRED: 'text-danger',
  NO_PLAN: 'text-text-muted',
}

/** A status pill. Always words plus colour, never colour alone (THEME.md §2). */
export default function StatusBadge({ status, endDate }: { status: MemberStatus; endDate: IsoDate | null }) {
  return (
    <span className={`inline-flex items-center gap-1.5 rounded-full bg-surface-2 px-2.5 py-0.5 text-xs font-medium whitespace-nowrap ${COLOURS[status]}`}>
      <span className="size-1.5 rounded-full bg-current" aria-hidden="true" />
      {statusLabel(status, endDate)}
    </span>
  )
}
