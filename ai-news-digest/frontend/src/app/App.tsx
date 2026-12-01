import { MutationCache, QueryCache, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { lazy, useEffect, useRef, useState } from 'react'
import { AuthProvider, useAuth } from 'react-oidc-context'
import { BrowserRouter, Navigate, Route, Routes, useNavigate } from 'react-router'
import { Toaster } from 'sonner'
import { ApiError } from '@/api/client'
import { TooltipProvider } from '@/components/ui/tooltip'
import { oidcConfig, takeTargetAfterLogin } from './auth'
import { AuthGate } from './AuthGate'
import { Layout } from './Layout'
import { useTheme } from './theme'

// Pages load on first use: the start page needs only the frame (smaller first download)
const DashboardPage = lazy(() =>
  import('@/features/dashboard/DashboardPage').then((m) => ({ default: m.DashboardPage })),
)
const TopicsPage = lazy(() => import('@/features/topics/TopicsPage').then((m) => ({ default: m.TopicsPage })))
const TopicFormPage = lazy(() => import('@/features/topics/TopicFormPage').then((m) => ({ default: m.TopicFormPage })))
const RunsPage = lazy(() => import('@/features/runs/RunsPage').then((m) => ({ default: m.RunsPage })))
const RunDetailPage = lazy(() => import('@/features/runs/RunDetailPage').then((m) => ({ default: m.RunDetailPage })))
const CostsPage = lazy(() => import('@/features/costs/CostsPage').then((m) => ({ default: m.CostsPage })))
const SchedulesPage = lazy(() =>
  import('@/features/schedules/SchedulesPage').then((m) => ({ default: m.SchedulesPage })),
)
const ModelsPage = lazy(() => import('@/features/models/ModelsPage').then((m) => ({ default: m.ModelsPage })))
const RecipientsPage = lazy(() =>
  import('@/features/recipients/RecipientsPage').then((m) => ({ default: m.RecipientsPage })),
)
const NotFoundPage = lazy(() => import('@/features/NotFoundPage').then((m) => ({ default: m.NotFoundPage })))

/** After the Keycloak redirect: on to the page where sign-in started. */
function SigninCallback() {
  const navigate = useNavigate()
  // Once only: the target is removed when read (StrictMode runs effects twice in development)
  const done = useRef(false)
  useEffect(() => {
    if (done.current) return
    done.current = true
    navigate(takeTargetAfterLogin(), { replace: true })
  }, [navigate])
  return null
}

function createQueryClient(onUnauthorized: () => void) {
  const handle = (error: unknown) => {
    // Expired session: sign in again instead of showing a 401 everywhere
    if (error instanceof ApiError && error.status === 401) onUnauthorized()
  }
  return new QueryClient({
    queryCache: new QueryCache({ onError: handle }),
    mutationCache: new MutationCache({ onError: handle }),
    defaultOptions: {
      queries: {
        staleTime: 30_000,
        refetchOnWindowFocus: true,
        retry: (count, error) => !(error instanceof ApiError && error.status < 500) && count < 2,
      },
    },
  })
}

function Providers({ children }: { children: React.ReactNode }) {
  const auth = useAuth()
  const [client] = useState(() => createQueryClient(() => void auth.removeUser()))
  const [theme] = useTheme()
  return (
    <QueryClientProvider client={client}>
      <TooltipProvider delayDuration={300}>
        {children}
        <Toaster position="bottom-right" theme={theme} richColors closeButton duration={5000} />
      </TooltipProvider>
    </QueryClientProvider>
  )
}

export function AppRoutes() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route index element={<DashboardPage />} />
        <Route path="topics" element={<TopicsPage />} />
        <Route path="topics/new" element={<TopicFormPage />} />
        <Route path="topics/:id" element={<TopicFormPage />} />
        <Route path="runs" element={<RunsPage />} />
        <Route path="runs/:id" element={<RunDetailPage />} />
        <Route path="costs" element={<CostsPage />} />
        <Route path="schedules" element={<SchedulesPage />} />
        <Route path="models" element={<ModelsPage />} />
        <Route path="recipients" element={<RecipientsPage />} />
        <Route path="login/callback" element={<SigninCallback />} />
        <Route path="login" element={<Navigate to="/" replace />} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  )
}

export function App() {
  return (
    <AuthProvider {...oidcConfig()}>
      <BrowserRouter>
        <Providers>
          <AuthGate>
            <AppRoutes />
          </AuthGate>
        </Providers>
      </BrowserRouter>
    </AuthProvider>
  )
}
