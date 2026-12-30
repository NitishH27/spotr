import { MessageCircle, Phone, UserPlus } from 'lucide-react'
import { Link, useSearchParams } from 'react-router'
import SelectField from '../../components/SelectField'
import { formatDate } from '../../lib/dates'
import { trialMessage, whatsappLink } from '../../lib/whatsapp'
import { useMe } from '../auth/api'
import { useLeads, useSetLeadStatus, type Lead, type LeadFilter, type LeadStatus } from './api'

const icon = { className: 'size-4', absoluteStrokeWidth: true, strokeWidth: 2, 'aria-hidden': true } as const
const FILTERS: { key: LeadFilter; label: string }[] = [
  { key: 'OPEN', label: 'open' },
  { key: 'JOINED', label: 'joined' },
  { key: 'LOST', label: 'lost' },
  { key: 'ALL', label: 'all' },
]
const STATUS_LABEL: Record<LeadStatus, string> = { NEW: 'new', CONTACTED: 'contacted', JOINED: 'joined', LOST: 'lost' }
const pretty = (e164: string) => e164.replace(/^\+91(\d{5})(\d{5})$/, '+91 $1 $2')

/** /app/leads (owner, more → trials): free-trial requests from the public page (PRD-007 §7). */
export default function LeadsPage() {
  const [params, setParams] = useSearchParams()
  const filter = (FILTERS.find((f) => f.key === params.get('status'))?.key ?? 'OPEN') as LeadFilter
  const leads = useLeads(filter)
  const gym = useMe().data?.gym

  return (
    <div className="flex flex-col gap-6">
      <h1 className="font-display text-[28px] leading-[34px] font-semibold">trial requests</h1>
      <div className="flex flex-wrap gap-2" role="group" aria-label="show">
        {FILTERS.map((f) => (
          <button key={f.key} type="button" aria-pressed={filter === f.key} onClick={() => setParams(f.key === 'OPEN' ? {} : { status: f.key }, { replace: true })}
            className={`min-h-11 rounded-full border border-transparent px-4 text-sm font-medium ${filter === f.key ? 'bg-fr shadow-fr text-on-fr' : 'bg-surface text-text-muted shadow-border hover:text-text'}`}>
            {f.label}
          </button>
        ))}
      </div>
      {leads.isPending ? (
        <p className="text-text-muted">loading…</p>
      ) : leads.isError ? (
        <p className="text-danger">that didn't go through. try again?</p>
      ) : leads.data.length === 0 ? (
        <p className="text-text-muted">
          {filter === 'OPEN' ? 'no trial requests to follow up. share your page: ' : 'nothing here yet.'}
          {filter === 'OPEN' && gym ? <Link to={`/g/${gym.slug}`} target="_blank" className="break-all text-accent underline-offset-4 hover:underline">{window.location.host}/g/{gym.slug}</Link> : null}
        </p>
      ) : (
        <ul className="grid grid-cols-[repeat(auto-fill,minmax(min(100%,24rem),1fr))] items-start gap-3">
          {leads.data.map((l) => <LeadRow key={l.id} lead={l} gymName={gym?.name ?? ''} />)}
        </ul>
      )}
    </div>
  )
}

function LeadRow({ lead, gymName }: { lead: Lead; gymName: string }) {
  const setStatus = useSetLeadStatus()
  const ten = lead.phone.replace(/^\+91/, '')
  const add = `/app/members/new?${new URLSearchParams({ name: lead.name, phone: ten, lead: lead.id })}`
  return (
    <li className="flex flex-col gap-3 rounded-lg border border-transparent bg-surface p-4 shadow-border">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <span className="flex flex-col">
          <span className="font-medium">
            {lead.name} {lead.status === 'NEW' ? <span className="ms-1 rounded-full bg-fr shadow-fr px-2 py-0.5 text-xs font-semibold text-on-fr">new</span> : null}
          </span>
          <span className="text-sm text-text-muted tabular-nums">{pretty(lead.phone)} · wants to come {formatDate(lead.preferredDate)}</span>
          {lead.note ? <span className="text-sm">“{lead.note}”</span> : null}
        </span>
        <SelectField label="status" value={lead.status} disabled={setStatus.isPending}
          onChange={(e) => setStatus.mutate({ id: lead.id, status: e.target.value as LeadStatus })} className="w-36">
          {Object.entries(STATUS_LABEL).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
        </SelectField>
      </div>
      <div className="flex flex-wrap gap-2">
        <a href={`tel:${lead.phone}`} className="inline-flex min-h-11 items-center gap-2 rounded-md border border-transparent bg-surface-2 ps-3.5 pe-4 text-sm font-medium shadow-border">
          <Phone {...icon} />
          call
        </a>
        <a href={whatsappLink(lead.phone, trialMessage({ name: lead.name, gymName, day: lead.preferredDate }))} target="_blank" rel="noreferrer"
          className="inline-flex min-h-11 items-center gap-2 rounded-md border border-transparent bg-surface-2 ps-3.5 pe-4 text-sm font-medium shadow-border">
          <MessageCircle {...icon} />
          WhatsApp
        </a>
        {lead.status === 'JOINED' ? null : (
          <Link to={add} className="inline-flex min-h-11 items-center gap-2 rounded-md ps-3.5 pe-4 text-sm font-medium text-accent hover:bg-surface-2">
            <UserPlus {...icon} />
            add as member
          </Link>
        )}
      </div>
      {setStatus.error ? <p role="alert" className="text-sm text-danger">{setStatus.error.message}</p> : null}
    </li>
  )
}
