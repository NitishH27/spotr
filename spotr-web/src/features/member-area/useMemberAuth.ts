import { createContext, useContext } from 'react'
import type { AuthStatus } from '../auth/useAuth'

export type MemberAuthValue = {
  status: AuthStatus
  signedIn: (accessToken: string) => void
  signOut: () => Promise<void>
}

export const MemberAuthContext = createContext<MemberAuthValue | null>(null)

/** The member's sign-in state (separate from the owner's, PRD-004 Q11). */
export function useMemberAuth(): MemberAuthValue {
  const value = useContext(MemberAuthContext)
  if (!value) throw new Error('useMemberAuth must be used inside <MemberAuthProvider>')
  return value
}
