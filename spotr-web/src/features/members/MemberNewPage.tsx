import { useState, type FormEvent } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import Button from '../../components/Button'
import { ApiError } from '../../lib/api'
import { gymToday } from '../../lib/dates'
import { useSetLeadStatus } from '../leads/api'
import { usePlans } from '../plans/api'
import { useCreateMember } from './api'
import MemberDetailsFields from './MemberDetailsFields'
import { buildMembership, checkDetails, detailsBody, EMPTY_DETAILS, emptyMembership, type DetailsErrors, type MembershipErrors, type MembershipValue } from './memberForm'
import MembershipFields from './MembershipFields'

/**
 * /app/members/new: name, phone, optional plan + start date, then optional details (grill Q20).
 * From a trial request (PRD-007): ?name=&phone=&lead= prefill the form, and the request is marked joined once added.
 */
export default function MemberNewPage() {
  const plans = usePlans()
  const create = useCreateMember()
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const leadId = params.get('lead')
  const markJoined = useSetLeadStatus()
  const [details, setDetails] = useState(() => ({ ...EMPTY_DETAILS, name: params.get('name') ?? '', phone: params.get('phone') ?? '' }))
  const [membership, setMembership] = useState<MembershipValue>(() => emptyMembership(gymToday()))
  const [errors, setErrors] = useState<DetailsErrors & MembershipErrors>({})
  const [general, setGeneral] = useState('')

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const plan = plans.data?.find((p) => p.id === membership.planId)
    const built = plan ? buildMembership(membership, plan) : { errors: {}, input: undefined }
    const found = { ...checkDetails(details), ...built.errors }
    setErrors(found)
    setGeneral('')
    if (Object.keys(found).length > 0) return
    create.mutate(
      { ...detailsBody(details), membership: built.input },
      {
        onSuccess: (member) => {
          // the member is saved either way; a failed status update only leaves the request open in the list
          if (leadId) markJoined.mutate({ id: leadId, status: 'JOINED' })
          navigate(`/app/members/${member.id}`, { replace: true })
        },
        onError: (err) => {
          if (err instanceof ApiError && Object.keys(err.errors).length > 0) setErrors(err.errors)
          else setGeneral(err.message)
        },
      },
    )
  }

  return (
    <form onSubmit={submit} noValidate className="flex max-w-md flex-col gap-5">
      <h1 className="font-display text-[28px] leading-[34px] font-semibold">add a member</h1>
      <MemberDetailsFields value={details} onChange={setDetails} errors={errors}>
        <MembershipFields plans={plans.data ?? []} value={membership} onChange={setMembership} allowNone errors={errors} />
      </MemberDetailsFields>
      {general ? (
        <p role="alert" className="text-sm text-danger">
          {general}
        </p>
      ) : null}
      <Button type="submit" loading={create.isPending} className="sm:self-start">
        add member
      </Button>
    </form>
  )
}
