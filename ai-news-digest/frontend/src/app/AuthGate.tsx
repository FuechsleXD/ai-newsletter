import { LogIn, ShieldAlert } from 'lucide-react'
import { useEffect, type ReactNode } from 'react'
import { useAuth } from 'react-oidc-context'
import { useTranslation } from 'react-i18next'
import logo from '@/assets/logo-large.webp'
import { setTokenSource } from '@/api/client'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { rememberSignedIn, shouldResumeSession, signIn, useCurrentUser } from './auth'
import { Header } from './Header'

/** Start page when not signed in: big logo, one sentence, sign-in button (section 5). */
export function LoginPage({ error }: { error?: string }) {
  const { t } = useTranslation()
  const auth = useAuth()
  return (
    <div className="min-h-screen">
      <Header />
      <main id="main" className="mx-auto flex max-w-2xl flex-col items-center gap-6 px-4 py-12 text-center">
        <img src={logo} alt="AI News Digest" className="w-full max-w-lg rounded-xl" width={960} height={640} />
        <div>
          <h1>AI News Digest</h1>
          <p className="mt-2 text-text-muted">{t('login.claim')}</p>
        </div>
        {error && (
          <p role="alert" className="rounded-md bg-error-bg px-3 py-2 text-error-text">
            {t('login.failed')}: {error}
          </p>
        )}
        <Button size="lg" onClick={() => signIn(auth)}>
          <LogIn aria-hidden="true" />
          {t('header.signIn')}
        </Button>
      </main>
    </div>
  )
}

function NoRole() {
  const { t } = useTranslation()
  return (
    <div className="min-h-screen">
      <Header />
      <main id="main" className="mx-auto flex max-w-xl flex-col items-center gap-4 px-4 py-16 text-center">
        <ShieldAlert className="size-10 text-warning-text" aria-hidden="true" />
        <h1>{t('login.noRoleTitle')}</h1>
        <p className="text-text-muted">{t('login.noRoleText')}</p>
      </main>
    </div>
  )
}

/**
 * Lets the app through only when signed in with a role; hands the access token to the API client.
 * The sign-in callback (/login/callback) is handled here as well.
 */
export function AuthGate({ children }: { children: ReactNode }) {
  const auth = useAuth()
  const user = useCurrentUser()

  useEffect(() => {
    setTokenSource(() => auth.user?.access_token)
    if (auth.user) rememberSignedIn()
  }, [auth.user])
  // Synchronously as well, so the first queries after sign-in already carry the token
  setTokenSource(() => auth.user?.access_token)

  const resume = !auth.isLoading && !auth.activeNavigator && !auth.isAuthenticated && !auth.error
  useEffect(() => {
    if (resume && shouldResumeSession()) signIn(auth)
  }, [resume, auth])

  if (auth.isLoading || auth.activeNavigator) {
    return (
      <div className="min-h-screen p-8" aria-busy="true">
        <Skeleton className="mx-auto h-16 w-48" />
      </div>
    )
  }
  if (!auth.isAuthenticated || !user) {
    return <LoginPage error={auth.error?.message} />
  }
  if (user.roles.length === 0) {
    return <NoRole />
  }
  return <>{children}</>
}
