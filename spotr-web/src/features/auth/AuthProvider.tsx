import { useQueryClient } from '@tanstack/react-query'
import { useEffect, useState, type ReactNode } from 'react'
import { refreshSession, setAccessToken, setOnSessionLost } from '../../lib/api'
import { logout } from './api'
import { AuthContext, type AuthStatus } from './useAuth'

// Restore the session once per page load (StrictMode runs effects twice in dev).
let restoring: Promise<boolean> | null = null
function restoreOnce() {
  restoring ??= refreshSession().then(Boolean)
  return restoring
}

/** Knows whether someone is signed in. On load it uses the refresh cookie to stay signed in across reloads. */
export default function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
  const [status, setStatus] = useState<AuthStatus>('loading')

  useEffect(() => {
    let active = true
    restoreOnce().then((ok) => {
      if (active) setStatus(ok ? 'signedIn' : 'signedOut')
    })
    setOnSessionLost(() => {
      setAccessToken(null)
      queryClient.clear()
      setStatus('signedOut')
    })
    return () => {
      active = false
      setOnSessionLost(null)
    }
  }, [queryClient])

  const signedIn = (accessToken: string) => {
    queryClient.clear() // a new person may be signing in on this device (e.g. a trainer joining on the owner's phone)
    setAccessToken(accessToken)
    setStatus('signedIn')
  }

  const signOut = async () => {
    try {
      await logout()
    } finally {
      setAccessToken(null)
      queryClient.clear()
      setStatus('signedOut')
    }
  }

  return <AuthContext value={{ status, signedIn, signOut }}>{children}</AuthContext>
}
