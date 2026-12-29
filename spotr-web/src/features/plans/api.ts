import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../lib/api'
import type { DurationUnit } from '../../lib/dates'

export type Plan = {
  id: string
  name: string
  durationCount: number
  durationUnit: DurationUnit
  priceMinor: number
  archived: boolean
}

export type PlanInput = Pick<Plan, 'name' | 'durationCount' | 'durationUnit' | 'priceMinor'>

/** Active plans by default; `archived = true` for the archived list. Sorted by name on the server. */
export function usePlans(archived = false) {
  return useQuery({
    queryKey: ['plans', { archived }],
    queryFn: () => api<Plan[]>(`/app/plans?archived=${archived}`),
  })
}

/** Creates a plan (no id) or updates one. */
export function useSavePlan(id?: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (input: PlanInput) =>
      api<Plan>(id ? `/app/plans/${id}` : '/app/plans', { method: id ? 'PUT' : 'POST', body: JSON.stringify(input) }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['plans'] }),
  })
}

export function useSetPlanArchived() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, archived }: { id: string; archived: boolean }) =>
      api<Plan>(`/app/plans/${id}/${archived ? 'archive' : 'restore'}`, { method: 'POST' }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['plans'] }),
  })
}
