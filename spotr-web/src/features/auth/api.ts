import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../lib/api'
import type { Colours } from '../../lib/colours'
import type { Gym } from '../gym/api'

export type Staff = { id: string; name: string; email: string; phone: string; role: 'OWNER' | 'TRAINER'; colours: Colours }
export type AuthResponse = { accessToken: string; staff: Staff }
export type Me = { staff: Staff; gym: Gym | null }

export type SignupInput = { name: string; email: string; phone: string; password: string }
export type SigninInput = { email: string; password: string }

const post = (body: unknown): RequestInit => ({ method: 'POST', body: JSON.stringify(body) })

export function useSignup() {
  return useMutation({ mutationFn: (input: SignupInput) => api<AuthResponse>('/auth/staff/signup', post(input)) })
}

export function useSignin() {
  return useMutation({ mutationFn: (input: SigninInput) => api<AuthResponse>('/auth/staff/signin', post(input)) })
}

export function logout() {
  return api<void>('/auth/staff/logout', { method: 'POST' })
}

/** The signed-in staff member and their gym (null until setup). */
export function useMe(enabled = true) {
  return useQuery({ queryKey: ['me'], queryFn: () => api<Me>('/app/me'), enabled, staleTime: 60_000 })
}

/** My own colours, over the gym's (PRD-010). Any staff member. */
export function useSaveMyColours() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (colours: Colours) => api<Colours>('/app/me/colours', { method: 'PUT', body: JSON.stringify(colours) }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['me'] }),
  })
}

/** True for the gym owner, false for a trainer or while the role isn't known yet (PRD-006): screens hide what the API would refuse anyway. */
export function useIsOwner(): boolean {
  return useMe().data?.staff.role === 'OWNER'
}
