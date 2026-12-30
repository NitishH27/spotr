import { useMutation, useQuery } from '@tanstack/react-query'
import { api } from '../../lib/api'
import type { DurationUnit, IsoDate } from '../../lib/dates'
import type { Colours } from '../../lib/colours'
import type { OpeningHours } from '../gym/api'

export type PublicGym = {
  name: string
  slug: string
  addressLine: string
  area: string
  city: string
  pincode: string
  contactPhone: string
  openingHours: OpeningHours
  plans: { name: string; durationCount: number; durationUnit: DurationUnit; priceMinor: number }[] // cheapest first
  colours: Colours   // the gym's brand (PRD-010)
}

export type TrialInput = { name: string; phone: string; preferredDate: IsoDate; note: string; website: string }

/** Anyone can read a gym's page (PRD-007). */
export function usePublicGym(slug: string) {
  return useQuery({ queryKey: ['public-gym', slug], queryFn: () => api<PublicGym>(`/public/gyms/${encodeURIComponent(slug)}`), retry: false })
}

export function useRequestTrial(slug: string) {
  return useMutation({
    mutationFn: (input: TrialInput) => api<void>(`/public/gyms/${encodeURIComponent(slug)}/trials`, { method: 'POST', body: JSON.stringify(input) }),
  })
}
