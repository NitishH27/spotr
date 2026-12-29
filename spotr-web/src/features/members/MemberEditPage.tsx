import { useState, type FormEvent } from 'react'
import { useNavigate, useParams } from 'react-router'
import Button from '../../components/Button'
import { ApiError } from '../../lib/api'
import { useMember, useUpdateMember, type MemberDetail } from './api'
import MemberDetailsFields from './MemberDetailsFields'
import { checkDetails, detailsBody, detailsFrom, type DetailsErrors } from './memberForm'

/** /app/members/:id/edit: details only; plans are started from the member page. */
export default function MemberEditPage() {
  const { id = '' } = useParams()
  const member = useMember(id)
  if (member.isPending) return <p className="text-text-muted">loading…</p>
  if (member.isError) return <p className="text-text-muted">this member doesn't exist.</p>
  return <EditForm member={member.data} />
}

function EditForm({ member }: { member: MemberDetail }) {
  const update = useUpdateMember(member.id)
  const navigate = useNavigate()
  const [details, setDetails] = useState(() => detailsFrom(member))
  const [errors, setErrors] = useState<DetailsErrors>({})
  const [general, setGeneral] = useState('')

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const found = checkDetails(details)
    setErrors(found)
    setGeneral('')
    if (Object.keys(found).length > 0) return
    update.mutate(detailsBody(details), {
      onSuccess: () => navigate(`/app/members/${member.id}`),
      onError: (err) => {
        if (err instanceof ApiError && Object.keys(err.errors).length > 0) setErrors(err.errors)
        else setGeneral(err.message)
      },
    })
  }

  return (
    <form onSubmit={submit} noValidate className="flex max-w-md flex-col gap-5">
      <h1 className="font-display text-[28px] leading-[34px] font-semibold">edit {member.name}</h1>
      <MemberDetailsFields value={details} onChange={setDetails} errors={errors} />
      {general ? (
        <p role="alert" className="text-sm text-danger">
          {general}
        </p>
      ) : null}
      <Button type="submit" loading={update.isPending} className="sm:self-start">
        save changes
      </Button>
    </form>
  )
}
