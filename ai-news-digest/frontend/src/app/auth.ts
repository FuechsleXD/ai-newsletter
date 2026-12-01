import type { AuthProviderProps } from 'react-oidc-context'
import { InMemoryWebStorage, WebStorageStateStore } from 'oidc-client-ts'
import { useAuth } from 'react-oidc-context'

/**
 * Login with Keycloak (Authorization Code + PKCE, public client newsdigest-ui, docs/06-security.md).
 * Production: the realm lies under the same domain (https://<domain>/auth/realms/newsdigest).
 * Locally the Keycloak of docker-compose.yml answers without the /auth prefix
 * (VITE_OIDC_AUTHORITY in .env.development).
 */
export function oidcConfig(): AuthProviderProps {
  const origin = window.location.origin
  return {
    authority: import.meta.env.VITE_OIDC_AUTHORITY || `${origin}/auth/realms/newsdigest`,
    client_id: 'newsdigest-ui',
    // Not under /auth: in production Caddy sends /auth/* to Keycloak
    redirect_uri: `${origin}/login/callback`,
    post_logout_redirect_uri: `${origin}/`,
    response_type: 'code',
    scope: 'openid profile',
    automaticSilentRenew: true,
    // Tokens only in memory, never in web storage (docs/06-security.md); after a reload the app
    // signs in again through the Keycloak session (resumeSession), without a password
    userStore: new WebStorageStateStore({ store: new InMemoryWebStorage() }),
    // Removes code and state from the address; the route /login/callback then navigates on
    onSigninCallback: () => {
      window.history.replaceState({}, document.title, window.location.pathname)
    },
  }
}

export type Role = 'ADMIN' | 'VIEWER'

/** Realm roles from the access token (realm_access.roles); the API checks them again. */
export function rolesOf(accessToken: string | undefined): Role[] {
  if (!accessToken) return []
  try {
    const payload = accessToken.split('.')[1]
    if (!payload) return []
    const json = atob(payload.replace(/-/g, '+').replace(/_/g, '/'))
    const claims = JSON.parse(decodeURIComponent(escape(json))) as {
      realm_access?: { roles?: string[] }
    }
    return (claims.realm_access?.roles ?? []).filter((role): role is Role => role === 'ADMIN' || role === 'VIEWER')
  } catch {
    return []
  }
}

export interface CurrentUser {
  name: string
  roles: Role[]
  isAdmin: boolean
}

export function useCurrentUser(): CurrentUser | undefined {
  const auth = useAuth()
  if (!auth.user) return undefined
  const roles = rolesOf(auth.user.access_token)
  const profile = auth.user.profile
  return {
    name: profile.preferred_username ?? profile.name ?? '',
    roles,
    isAdmin: roles.includes('ADMIN'),
  }
}

export function useIsAdmin() {
  return useCurrentUser()?.isAdmin ?? false
}

/** Where to go after sign-in (stored before the redirect to Keycloak). */
export function takeTargetAfterLogin(): string {
  const target = sessionStorage.getItem('newsdigest.afterLogin')
  sessionStorage.removeItem('newsdigest.afterLogin')
  return target && target.startsWith('/') && !target.startsWith('/login') ? target : '/'
}

const SIGNED_IN = 'newsdigest.signedIn'
const RESUMED_AT = 'newsdigest.resumedAt'

/** Remembers the current page and redirects to the Keycloak login. */
export function signIn(auth: ReturnType<typeof useAuth>) {
  sessionStorage.setItem('newsdigest.afterLogin', window.location.pathname + window.location.search)
  void auth.signinRedirect()
}

/** Signs out at Keycloak; a reload then no longer signs in again by itself. */
export function signOut(auth: ReturnType<typeof useAuth>) {
  sessionStorage.removeItem(SIGNED_IN)
  void auth.signoutRedirect()
}

/** Marks this tab as signed in (only a flag, no token). */
export function rememberSignedIn() {
  sessionStorage.setItem(SIGNED_IN, '1')
}

/**
 * After a reload the tokens are gone (memory only). If this tab was signed in, sign in again
 * through the Keycloak session; at most once per 30 s, so a failing sign-in cannot loop.
 */
export function shouldResumeSession(now = Date.now()): boolean {
  if (sessionStorage.getItem(SIGNED_IN) !== '1') return false
  const last = Number(sessionStorage.getItem(RESUMED_AT) ?? 0)
  if (now - last < 30_000) return false
  sessionStorage.setItem(RESUMED_AT, String(now))
  return true
}
