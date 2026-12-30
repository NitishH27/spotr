import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../lib/api'
import type { IsoDate, MemberStatus } from '../../lib/dates'
import type { Gym } from '../gym/api'
import type { Membership, PaymentMethod } from '../members/api'
import type { Colours } from '../../lib/colours'

export type MemberHome = {
  name: string
  phone: string
  gym: Gym
  status: MemberStatus
  latest: Membership | null
  renewMinor: number | null
  payments: { amountMinor: number; method: PaymentMethod; paidOn: IsoDate; planName: string }[]
  lastVisit: IsoDate | null
  visitsThisMonth: number
  checkedInToday: boolean
  colours: Colours   // personal (PRD-010); the gym's are on gym.colours
}

export type CheckInResult = { alreadyCheckedIn: boolean; checkedInAt: string; visitsThisMonth: number }

/** The member scanned the poster (PRD-005 §5.3). */
export function checkIn(code: string) {
  return api<CheckInResult>('/me/checkins', post({ code }))
}

export type MemberSession = { accessToken: string; member: { id: string; name: string; gymName: string } }
export type GymChoices = { choices: { memberId: string; gymName: string }[] }

const post = (body: unknown): RequestInit => ({ method: 'POST', body: JSON.stringify(body) })

export function requestCode(phone: string) {
  return api<{ message: string }>('/auth/member/otp', post({ phone }))
}

/** Signed in, or the list of gyms to choose from (PRD-004 §5.3). */
export function verifyCode(phone: string, code: string, memberId?: string) {
  return api<MemberSession | GymChoices>('/auth/member/verify', post({ phone, code, memberId }))
}

export function memberLogout() {
  return api<void>('/auth/member/logout', { method: 'POST' })
}

export function useMemberHome(enabled: boolean) {
  return useQuery({ queryKey: ['member-home'], queryFn: () => api<MemberHome>('/me'), enabled })
}

/** The member's own colours, over the gym's (PRD-010). */
export function useSaveMemberColours() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (colours: Colours) => api<Colours>('/me/colours', { method: 'PUT', body: JSON.stringify(colours) }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['member-home'] }),
  })
}
