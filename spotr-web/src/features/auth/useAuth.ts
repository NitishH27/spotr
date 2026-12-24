import { createContext, useContext } from 'react'

export type AuthStatus = 'loading' | 'signedIn' | 'signedOut'

export type AuthContextValue = {
  status: AuthStatus
  /** Call after sign-up/sign-in succeeded with the token from the response. */
  signedIn: (accessToken: string) => void
  signOut: () => Promise<void>
}

export const AuthContext = createContext<AuthContextValue | null>(null)

export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext)
  if (!value) throw new Error('useAuth must be used inside <AuthProvider>')
  return value
}
