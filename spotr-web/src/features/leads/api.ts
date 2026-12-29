import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../lib/api'
import type { IsoDate } from '../../lib/dates'

export type LeadStatus = 'NEW' | 'CONTACTED' | 'JOINED' | 'LOST'
export type LeadFilter = 'OPEN' | 'JOINED' | 'LOST' | 'ALL'
export type Lead = { id: string; name: string; phone: string; preferredDate: IsoDate; note: string | null; status: LeadStatus; createdAt: string }

/** The owner's trial requests (PRD-007). OPEN = new + contacted. */
export function useLeads(filter: LeadFilter) {
  return useQuery({ queryKey: ['leads', filter], queryFn: () => api<Lead[]>(`/app/leads?status=${filter}`) })
}

/** "N new trial requests" for the dashboard. */
export function useLeadSummary(enabled = true) {
  return useQuery({ queryKey: ['leads', 'summary'], queryFn: () => api<{ newCount: number }>('/app/leads/summary'), enabled })
}

export function useSetLeadStatus() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, status }: { id: string; status: LeadStatus }) =>
      api<Lead>(`/app/leads/${id}/status`, { method: 'PUT', body: JSON.stringify({ status }) }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['leads'] }),
  })
}
