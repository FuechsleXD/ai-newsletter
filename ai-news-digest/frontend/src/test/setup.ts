import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import type { ReactNode } from 'react'
import { afterAll, afterEach, beforeAll, beforeEach, vi } from 'vitest'
import i18n from '@/i18n'
import { authState, tokenWithRoles } from './auth-mock'
import { server } from './server'

// Signed in without Keycloak; the roles come from authState (renderApp)
vi.mock('react-oidc-context', () => ({
  useAuth: () => ({
    isLoading: false,
    isAuthenticated: authState.signedIn,
    activeNavigator: undefined,
    user: authState.signedIn
      ? { access_token: tokenWithRoles(authState.roles), profile: { preferred_username: 'tester' } }
      : null,
    signinRedirect: vi.fn<() => Promise<void>>(),
    signoutRedirect: vi.fn<() => Promise<void>>(),
    removeUser: vi.fn<() => Promise<void>>(),
  }),
  AuthProvider: ({ children }: { children: ReactNode }) => children,
}))

// jsdom lacks these browser APIs that Radix and the theme use
class ResizeObserverStub {
  observe() {}
  unobserve() {}
  disconnect() {}
}
globalThis.ResizeObserver ??= ResizeObserverStub as unknown as typeof ResizeObserver
window.matchMedia ??= ((query: string) => ({
  matches: false,
  media: query,
  onchange: null,
  addListener: () => {},
  removeListener: () => {},
  addEventListener: () => {},
  removeEventListener: () => {},
  dispatchEvent: () => false,
})) as typeof window.matchMedia
window.scrollTo = () => {}
Element.prototype.scrollIntoView ??= () => {}
Element.prototype.hasPointerCapture ??= () => false
Element.prototype.releasePointerCapture ??= () => {}

// No real HTTP calls in tests (golden rule 10): unknown requests fail the test
beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
// German as in production by default; jsdom reports an English browser
beforeEach(async () => {
  authState.signedIn = true
  await i18n.changeLanguage('de')
})
afterEach(() => {
  cleanup()
  server.resetHandlers()
})
afterAll(() => server.close())
