import { LoaderCircle } from 'lucide-react'
import { Navigate, Outlet } from 'react-router'
import Button from '../../components/Button'
import { useMe } from './api'
import { useAuth } from './useAuth'

// Route guards (PRD-001 §5.9): signed out → /signin, no gym yet → /setup, gym → the dashboard.

export function FullPageSpinner() {
  return (
    <div className="flex min-h-dvh items-center justify-center" role="status">
      <LoaderCircle className="size-6 animate-spin text-text-muted" aria-hidden="true" />
      <span className="sr-only">loading</span>
    </div>
  )
}

function LoadFailed({ retry }: { retry: () => void }) {
  return (
    <div className="flex min-h-dvh flex-col items-center justify-center gap-4 px-4 text-center">
      <p className="text-text-muted">that didn't go through. try again?</p>
      <Button variant="secondary" onClick={retry}>
        try again
      </Button>
    </div>
  )
}

/** `/` → wherever you belong. */
export function RootRedirect() {
  const { status } = useAuth()
  if (status === 'loading') return <FullPageSpinner />
  return <Navigate to={status === 'signedIn' ? '/app' : '/signin'} replace />
}

/** Sign-in and sign-up: already signed in → the app. */
export function RequireSignedOut() {
  const { status } = useAuth()
  if (status === 'loading') return <FullPageSpinner />
  return status === 'signedIn' ? <Navigate to="/app" replace /> : <Outlet />
}

/** Wraps /setup (needs: signed in, no gym) or /app (needs: signed in, gym). */
export function RequireSignedIn({ gym }: { gym: 'none' | 'required' }) {
  const { status } = useAuth()
  const me = useMe(status === 'signedIn')
  if (status === 'signedOut') return <Navigate to="/signin" replace />
  if (me.isError) return <LoadFailed retry={() => me.refetch()} />
  if (status === 'loading' || !me.data) return <FullPageSpinner />
  const hasGym = me.data.gym !== null
  if (gym === 'required' && !hasGym) return <Navigate to="/setup" replace />
  if (gym === 'none' && hasGym) return <Navigate to="/app" replace />
  return <Outlet />
}
