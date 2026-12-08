import { StrictMode, Suspense, lazy, type ReactNode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import './index.css'
import { AppShell } from './components/AppShell'
import { Spinner, Toaster } from './components/ui'
import { ApiError } from './lib/api'
import { AuthProvider, isAdmin, useAuth } from './lib/auth'
import { Login } from './pages/auth/Login'
import { Register } from './pages/auth/Register'
import { ForgotPassword, OAuthCallback, ResetPassword, VerifyEmail } from './pages/auth/Recovery'
import { Onboarding } from './pages/auth/Onboarding'
import { Dashboard } from './pages/Dashboard'
import { Tasks } from './pages/Tasks'
import { Focus } from './pages/Focus'
import { FocusProvider } from './lib/focus'
import { Sessions } from './pages/Sessions'
import { Subjects } from './pages/Subjects'
import { SettingsPage } from './pages/Settings'
import { Admin } from './pages/admin/Admin'

// The tutor brings in the Markdown and maths renderers, so it is only downloaded when opened.
const Tutor = lazy(() => import('./pages/Tutor').then((module) => ({ default: module.Tutor })))
// The Code Lab brings in the Monaco editor, which is large, so it is also loaded on demand.
const CodeLab = lazy(() => import('./pages/code/CodeLab').then((module) => ({ default: module.CodeLab })))
const ProblemPage = lazy(() => import('./pages/code/ProblemPage').then((module) => ({ default: module.ProblemPage })))

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      refetchOnWindowFocus: false,
      // Retrying will not fix "not allowed" or "not found".
      retry: (failures, error) => !(error instanceof ApiError && error.status < 500) && failures < 2,
    },
  },
})

function FullPageSpinner() {
  return (
    <div className="flex min-h-full items-center justify-center">
      <Spinner />
    </div>
  )
}

/** Pages that need a signed-in user. Unfinished onboarding is completed first. */
function Protected({ children, allowUnonboarded = false }: { children: ReactNode; allowUnonboarded?: boolean }) {
  const { status, user } = useAuth()
  const location = useLocation()

  if (status === 'loading') return <FullPageSpinner />
  if (status === 'signedOut' || !user) {
    const next = location.pathname === '/' ? '' : `?next=${encodeURIComponent(location.pathname)}`
    return <Navigate to={`/login${next}`} replace />
  }
  if (!user.onboarded && !allowUnonboarded) return <Navigate to="/onboarding" replace />
  return <>{children}</>
}

/** Sign-in and sign-up are pointless for someone already signed in. */
function PublicOnly({ children }: { children: ReactNode }) {
  const { status } = useAuth()
  if (status === 'loading') return <FullPageSpinner />
  if (status === 'signedIn') return <Navigate to="/" replace />
  return <>{children}</>
}

/** The server enforces this too; hiding the page just avoids showing a screen full of errors. */
function AdminOnly({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  return isAdmin(user) ? <>{children}</> : <Navigate to="/" replace />
}

/** The Code Lab is for developer accounts; the server refuses everyone else as well. */
function DeveloperOnly({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  return user?.userType === 'DEVELOPER' ? <>{children}</> : <Navigate to="/" replace />
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <BrowserRouter>
          <Routes>
            <Route path="/login" element={<PublicOnly><Login /></PublicOnly>} />
            <Route path="/register" element={<PublicOnly><Register /></PublicOnly>} />
            <Route path="/forgot-password" element={<ForgotPassword />} />
            <Route path="/reset-password" element={<ResetPassword />} />
            <Route path="/verify-email" element={<VerifyEmail />} />
            <Route path="/oauth/callback" element={<OAuthCallback />} />
            <Route path="/onboarding" element={<Protected allowUnonboarded><Onboarding /></Protected>} />
            <Route element={<Protected><FocusProvider><AppShell /></FocusProvider></Protected>}>
              <Route index element={<Dashboard />} />
              <Route path="tasks" element={<Tasks />} />
              <Route path="focus" element={<Focus />} />
              <Route path="tutor" element={<Suspense fallback={<Spinner />}><Tutor /></Suspense>} />
              <Route path="code" element={<DeveloperOnly><Suspense fallback={<Spinner />}><CodeLab /></Suspense></DeveloperOnly>} />
              <Route path="code/:slug" element={<DeveloperOnly><Suspense fallback={<Spinner />}><ProblemPage /></Suspense></DeveloperOnly>} />
              <Route path="sessions" element={<Sessions />} />
              <Route path="subjects" element={<Subjects />} />
              <Route path="settings" element={<SettingsPage />} />
              <Route path="admin" element={<AdminOnly><Admin /></AdminOnly>} />
            </Route>
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </BrowserRouter>
        <Toaster />
      </AuthProvider>
    </QueryClientProvider>
  </StrictMode>,
)
