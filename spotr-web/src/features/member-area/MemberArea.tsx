import { Navigate, Route, Routes, useLocation } from 'react-router'
import { FullPageSpinner } from '../auth/guards'
import CheckInPage from './CheckInPage'
import MemberAuthProvider from './MemberAuthProvider'
import MemberHomePage from './MemberHomePage'
import MemberSignInPage from './MemberSignInPage'
import { useMemberAuth } from './useMemberAuth'
import { useBrandColours } from '../../lib/useBrandColours'
import { useMemberHome } from './api'

/** Everything under /me, loaded lazily so the owner dashboard and the member pages never download each other. */
export default function MemberArea() {
  return (
    <MemberAuthProvider>
      <MemberRoutes />
    </MemberAuthProvider>
  )
}

function MemberRoutes() {
  const { status } = useMemberAuth()
  const location = useLocation()
  const signedIn = status === 'signedIn'
  const home = useMemberHome(signedIn).data
  useBrandColours(home?.colours, home?.gym.colours) // PRD-010: the member's colours, else their gym's
  if (status === 'loading') return <FullPageSpinner />
  // after signing in, go back where the member was headed (e.g. a check-in link), but only to a member page
  const next = new URLSearchParams(location.search).get('next')
  const afterSignIn = next?.startsWith('/me/') ? next : '/me'
  return (
    <Routes>
      <Route path="signin" element={signedIn ? <Navigate to={afterSignIn} replace /> : <MemberSignInPage />} />
      <Route index element={signedIn ? <MemberHomePage /> : <Navigate to="/me/signin" replace />} />
      {/* signed out: sign in first, then come back to this exact check-in link (PRD-005 §7) */}
      <Route path="checkin" element={signedIn ? <CheckInPage /> : <Navigate to={`/me/signin?next=${encodeURIComponent(location.pathname + location.search)}`} replace />} />
      <Route path="*" element={<Navigate to="/me" replace />} />
    </Routes>
  )
}
