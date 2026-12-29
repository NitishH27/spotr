import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../lib/api'
import type { IsoDate } from '../../lib/dates'
import type { AuthResponse } from '../auth/api'
import type { OpeningHours } from '../gym/api'

export type Trainer = { id: string; name: string; phone: string; email: string; active: boolean; shifts: OpeningHours | null }
export type PendingInvite = { id: string; name: string; phone: string; expiresAt: string }
export type TrainersPage = { trainers: Trainer[]; invites: PendingInvite[] }
export type InviteCreated = { id: string; token: string; expiresAt: string }
export type MyClient = { packageId: string; memberId: string; memberName: string; sessionsTotal: number; sessionsUsed: number; startDate: IsoDate }

export function useTrainers(enabled = true) {
  return useQuery({ queryKey: ['trainers'], queryFn: () => api<TrainersPage>('/app/trainers'), enabled })
}

export function useInviteTrainer() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (input: { name: string; phone: string }) => api<InviteCreated>('/app/trainers/invites', { method: 'POST', body: JSON.stringify(input) }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['trainers'] }),
  })
}

export function useSetTrainerActive() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, active }: { id: string; active: boolean }) => api<Trainer>(`/app/trainers/${id}/${active ? 'activate' : 'deactivate'}`, { method: 'POST' }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['trainers'] }),
  })
}

export function useSetShifts() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, shifts }: { id: string; shifts: OpeningHours }) => api<Trainer>(`/app/trainers/${id}/shifts`, { method: 'PUT', body: JSON.stringify(shifts) }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['trainers'] }),
  })
}

/** The signed-in trainer's own record (shifts). */
export function useMyTrainer() {
  return useQuery({ queryKey: ['trainers', 'me'], queryFn: () => api<Trainer>('/app/trainers/me') })
}

/** The signed-in trainer's PT clients (PRD-006 Q12). */
export function useMyClients() {
  return useQuery({ queryKey: ['pt', 'mine'], queryFn: () => api<MyClient[]>('/app/pt/mine') })
}

export function inviteInfo(token: string) {
  return api<{ gymName: string; name: string; phone: string }>(`/public/invites/${encodeURIComponent(token)}`)
}

export function acceptInvite(input: { token: string; email: string; password: string }) {
  return api<AuthResponse>('/auth/staff/accept-invite', { method: 'POST', body: JSON.stringify(input) })
}
