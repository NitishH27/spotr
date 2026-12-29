import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { lazy, Suspense } from 'react'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router'
import AuthProvider from './features/auth/AuthProvider'
import { FullPageSpinner, RequireSignedIn, RequireSignedOut, RootRedirect } from './features/auth/guards'
import SignInPage from './features/auth/SignInPage'
import SignUpPage from './features/auth/SignUpPage'

const SetupPage = lazy(() => import('./features/gym/SetupPage'))
const AppRoutes = lazy(() => import('./features/app-shell/AppRoutes'))
const MemberArea = lazy(() => import('./features/member-area/MemberArea'))
const JoinPage = lazy(() => import('./features/trainers/JoinPage'))
const PublicGymPage = lazy(() => import('./features/public-page/PublicGymPage'))

// 401s are handled by lib/api.ts (refresh once); retrying them again here would just repeat the failure.
const queryClient = new QueryClient({ defaultOptions: { queries: { retry: 1 } } })

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <BrowserRouter>
          <Suspense fallback={<FullPageSpinner />}>
            <Routes>
              <Route path="/" element={<RootRedirect />} />
              <Route element={<RequireSignedOut />}>
                <Route path="/signin" element={<SignInPage />} />
                <Route path="/signup" element={<SignUpPage />} />
              </Route>
              <Route element={<RequireSignedIn gym="none" />}>
                <Route path="/setup" element={<SetupPage />} />
              </Route>
              <Route element={<RequireSignedIn gym="required" />}>
                <Route path="/app/*" element={<AppRoutes />} />
              </Route>
              <Route path="/me/*" element={<MemberArea />} />
              <Route path="/join/:token" element={<JoinPage />} />
              <Route path="/g/:slug" element={<PublicGymPage />} />
              <Route path="*" element={<Navigate to="/" replace />} />
            </Routes>
          </Suspense>
        </BrowserRouter>
      </AuthProvider>
    </QueryClientProvider>
  )
}
