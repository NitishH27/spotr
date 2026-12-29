import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../lib/api'
import type { DurationUnit, IsoDate, MemberStatus } from '../../lib/dates'

export type Gender = 'MALE' | 'FEMALE' | 'OTHER' | 'UNSPECIFIED'
export type StatusFilter = MemberStatus | 'ARCHIVED' | ''

export type MemberRow = { id: string; name: string; phone: string; status: MemberStatus; planName: string | null; endDate: IsoDate | null }
export type MemberPage = { items: MemberRow[]; total: number; page: number; pageSize: number }
export type MemberSummary = { active: number; expiring: number; expired: number; noPlan: number }

export type PaymentMethod = 'UPI' | 'CASH'
export type Payment = { id: string; amountMinor: number; method: PaymentMethod; paidOn: IsoDate; note: string | null; voided: boolean; voidReason: string | null }

export type Membership = {
  id: string
  planId: string
  planName: string
  durationCount: number
  durationUnit: DurationUnit
  priceMinor: number
  startDate: IsoDate
  endDate: IsoDate
  joiningFeeMinor: number
  discountMinor: number
  dueMinor: number
  paidMinor: number
  balanceMinor: number
  paymentStatus: 'PAID' | 'PARTLY_PAID' | 'UNPAID'
  payments: Payment[] // newest first, voided included
}

export type MemberDetail = {
  id: string
  name: string
  phone: string
  gender: Gender | null
  dateOfBirth: IsoDate | null
  emergencyPhone: string | null
  notes: string | null
  archived: boolean
  status: MemberStatus
  memberships: Membership[] // newest first
  lastVisit: IsoDate | null
  visitsThisMonth: number
  checkedInToday: boolean
  ptPackages: PtPackage[]
}

export type PtPackage = {
  id: string
  trainerId: string
  trainerName: string
  sessionsTotal: number
  sessionsUsed: number
  priceMinor: number
  startDate: IsoDate
  sessions: { id: string; sessionOn: IsoDate }[] // newest first
}

export type PaymentInput = { amountMinor: number; method: PaymentMethod; paidOn?: IsoDate; note?: string }
export type MembershipInput = { planId: string; startDate?: IsoDate; joiningFeeMinor?: number; discountMinor?: number; payment?: PaymentInput }

export type MemberInput = {
  name: string
  phone: string
  gender?: Gender | null
  dateOfBirth?: IsoDate | null
  emergencyPhone?: string | null
  notes?: string | null
  membership?: MembershipInput
}

/** The member list, 50 at a time ("load more" fetches the next page). */
export function useMembers(filters: { q: string; status: StatusFilter; sort: 'name' | 'endDate' }) {
  return useInfiniteQuery({
    queryKey: ['members', 'list', filters],
    queryFn: ({ pageParam }) => {
      const params = new URLSearchParams({ q: filters.q, status: filters.status, sort: filters.sort, page: String(pageParam) })
      return api<MemberPage>(`/app/members?${params}`)
    },
    initialPageParam: 0,
    getNextPageParam: (last) => ((last.page + 1) * last.pageSize < last.total ? last.page + 1 : undefined),
  })
}

export function useMemberSummary() {
  return useQuery({ queryKey: ['members', 'summary'], queryFn: () => api<MemberSummary>('/app/members/summary') })
}

export function useMember(id: string) {
  return useQuery({ queryKey: ['members', id], queryFn: () => api<MemberDetail>(`/app/members/${id}`) })
}

/** Any change to a member can move them between lists and counts, so everything under ['members'] is refreshed. */
function useMemberMutation<T>(request: (input: T) => Promise<MemberDetail>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: request,
    onSuccess: (member) => {
      queryClient.setQueryData(['members', member.id], member)
      queryClient.invalidateQueries({ queryKey: ['fees'] })
      queryClient.invalidateQueries({ queryKey: ['checkins'] })
      queryClient.invalidateQueries({ queryKey: ['pt'] })
      return queryClient.invalidateQueries({ queryKey: ['members'] })
    },
  })
}

export function useCreateMember() {
  return useMemberMutation((input: MemberInput) => api<MemberDetail>('/app/members', { method: 'POST', body: JSON.stringify(input) }))
}

export function useUpdateMember(id: string) {
  return useMemberMutation((input: MemberInput) => api<MemberDetail>(`/app/members/${id}`, { method: 'PUT', body: JSON.stringify(input) }))
}

export function useSetMemberArchived(id: string) {
  return useMemberMutation((archived: boolean) => api<MemberDetail>(`/app/members/${id}/${archived ? 'archive' : 'restore'}`, { method: 'POST' }))
}

export function useStartPlan(id: string) {
  return useMemberMutation((input: MembershipInput) =>
    api<MemberDetail>(`/app/members/${id}/memberships`, { method: 'POST', body: JSON.stringify(input) }))
}

export function useRemoveMembership(memberId: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (membershipId: string) => api<void>(`/app/members/${memberId}/memberships/${membershipId}`, { method: 'DELETE' }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['fees'] }) // a removed unpaid plan leaves the dues list
      return queryClient.invalidateQueries({ queryKey: ['members'] })
    },
  })
}

export function useRecordPayment(memberId: string) {
  return useMemberMutation(({ membershipId, ...input }: PaymentInput & { membershipId: string }) =>
    api<MemberDetail>(`/app/members/${memberId}/memberships/${membershipId}/payments`, { method: 'POST', body: JSON.stringify(input) }))
}

export function useVoidPayment() {
  return useMemberMutation(({ paymentId, reason }: { paymentId: string; reason: string }) =>
    api<MemberDetail>(`/app/payments/${paymentId}/void`, { method: 'POST', body: JSON.stringify({ reason }) }))
}

/** Desk check-in for today (PRD-005 §5.4); repeats are harmless. */
export function useStaffCheckIn(memberId: string) {
  return useMemberMutation<void>(() => api<MemberDetail>(`/app/members/${memberId}/checkins`, { method: 'POST' }))
}

export function useUndoCheckIn(memberId: string) {
  return useMemberMutation<void>(() => api<MemberDetail>(`/app/members/${memberId}/checkins/today`, { method: 'DELETE' }))
}

export type SellPtInput = { trainerId: string; sessions: number; priceMinor: number; method: PaymentMethod; startDate?: IsoDate }

/** Owner sells a PT package, paid upfront (PRD-006 Q8). */
export function useSellPt(memberId: string) {
  return useMemberMutation((input: SellPtInput) =>
    api<MemberDetail>(`/app/members/${memberId}/pt-packages`, { method: 'POST', body: JSON.stringify(input) }))
}

/** Owner, or the package's trainer. */
export function useLogPtSession() {
  return useMemberMutation((packageId: string) => api<MemberDetail>(`/app/pt-packages/${packageId}/sessions`, { method: 'POST' }))
}

export function useDeletePtSession() {
  return useMemberMutation((sessionId: string) => api<MemberDetail>(`/app/pt-sessions/${sessionId}`, { method: 'DELETE' }))
}
