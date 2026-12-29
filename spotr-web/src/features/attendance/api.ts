import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../lib/api'
import type { IsoDate, MemberStatus } from '../../lib/dates'

export type TodayRow = { memberId: string; name: string; checkedInAt: string; source: 'MEMBER' | 'STAFF' }
export type Today = { day: IsoDate; count: number; items: TodayRow[] }
export type InactiveRow = { id: string; name: string; phone: string; status: MemberStatus; lastVisit: IsoDate | null }

export function useToday() {
  return useQuery({ queryKey: ['checkins', 'today'], queryFn: () => api<Today>('/app/checkins/today'), refetchInterval: 60_000 })
}

export function useInactive(days: number) {
  return useQuery({ queryKey: ['checkins', 'inactive', days], queryFn: () => api<InactiveRow[]>(`/app/checkins/inactive?days=${days}`) })
}

export function useCheckinCode() {
  return useQuery({ queryKey: ['checkins', 'code'], queryFn: () => api<{ code: string }>('/app/checkins/code') })
}

/** A new poster code; old posters stop working (PRD-005 §5.1). */
export function useNewCheckinCode() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => api<{ code: string }>('/app/gym/checkin-code', { method: 'POST' }),
    onSuccess: (data) => queryClient.setQueryData(['checkins', 'code'], data),
  })
}
