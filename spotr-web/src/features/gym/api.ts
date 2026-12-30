import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../lib/api'
import type { Me } from '../auth/api'
import type { Colours } from '../../lib/colours'

export type TimeRange = { from: string; to: string }
export type Day = { open: boolean; ranges: TimeRange[] }
export const DAY_KEYS = ['mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun'] as const
export type DayKey = (typeof DAY_KEYS)[number]
export type OpeningHours = Record<DayKey, Day>

export type Gym = {
  id: string
  name: string
  slug: string
  addressLine: string
  area: string | null
  city: string
  pincode: string
  upiId: string | null
  contactPhone: string
  timezone: string
  openingHours: OpeningHours
  colours: Colours   // the gym's brand colours (PRD-010)
}

/** What setup and settings send. Blank optional fields are sent as empty and become null on the server. */
export type GymInput = {
  name: string
  slug?: string
  addressLine: string
  area: string
  city: string
  pincode: string
  upiId: string
  contactPhone: string
  openingHours: OpeningHours
}

export const SLUG_PATTERN = /^[a-z0-9-]{3,40}$/

/** Puts the saved gym into the cached /me answer, so guards and the dashboard see it immediately. */
function useStoreGym() {
  const queryClient = useQueryClient()
  return (gym: Gym) => queryClient.setQueryData<Me>(['me'], (me) => (me ? { ...me, gym } : me))
}

export function useCreateGym() {
  const storeGym = useStoreGym()
  return useMutation({
    mutationFn: (input: GymInput) => api<Gym>('/app/gym', { method: 'POST', body: JSON.stringify(input) }),
    onSuccess: storeGym,
  })
}

/** The gym's brand colours (owner, PRD-010). */
export function useSaveGymColours() {
  const storeGym = useStoreGym()
  return useMutation({
    mutationFn: (colours: Colours) => api<Gym>('/app/gym/colours', { method: 'PUT', body: JSON.stringify(colours) }),
    onSuccess: storeGym,
  })
}

export function useUpdateGym() {
  const storeGym = useStoreGym()
  return useMutation({
    mutationFn: (input: GymInput) => api<Gym>('/app/gym', { method: 'PUT', body: JSON.stringify(input) }),
    onSuccess: storeGym,
  })
}

/** Is this gym link free? Only asks for well-formed links. */
export function useSlugAvailable(slug: string, enabled: boolean) {
  return useQuery({
    queryKey: ['gym', 'slug-available', slug],
    queryFn: () => api<{ available: boolean }>(`/app/gym/slug-available?slug=${encodeURIComponent(slug)}`),
    enabled: enabled && SLUG_PATTERN.test(slug),
    staleTime: 30_000,
  })
}
