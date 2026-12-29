import { useQueryClient } from '@tanstack/react-query'
import { useEffect, useState, type ReactNode } from 'react'
import { refreshSession, setAccessToken, setOnSessionLost } from '../../lib/api'
import type { AuthStatus } from '../auth/useAuth'
import { memberLogout } from './api'
import { MemberAuthContext } from './useMemberAuth'

let restoring: Promise<boolean> | null = null
function restoreOnce() {
  restoring ??= refreshSession('member').then(Boolean)
  return restoring
}

/** Members' version of AuthProvider: restores the member session from its own cookie once per page load. */
export default function MemberAuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
  const [status, setStatus] = useState<AuthStatus>('loading')

  useEffect(() => {
    let active = true
    restoreOnce().then((ok) => {
      if (active) setStatus(ok ? 'signedIn' : 'signedOut')
    })
    setOnSessionLost(() => {
      setAccessToken(null, 'member')
      queryClient.removeQueries({ queryKey: ['member-home'] })
      setStatus('signedOut')
    }, 'member')
    return () => {
      active = false
      setOnSessionLost(null, 'member')
    }
  }, [queryClient])

  const signedIn = (accessToken: string) => {
    setAccessToken(accessToken, 'member')
    setStatus('signedIn')
  }

  const signOut = async () => {
    try {
      await memberLogout()
    } finally {
      setAccessToken(null, 'member')
      queryClient.removeQueries({ queryKey: ['member-home'] })
      setStatus('signedOut')
    }
  }

  return <MemberAuthContext value={{ status, signedIn, signOut }}>{children}</MemberAuthContext>
}
