import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import { authState } from '@/test/auth-mock'
import { AuthGate } from './AuthGate'

function renderGate() {
  return render(
    <MemoryRouter>
      <AuthGate>
        <p>Inhalt der App</p>
      </AuthGate>
    </MemoryRouter>,
  )
}

describe('auth gate', () => {
  it('shows the start page with sign-in when not signed in', () => {
    authState.signedIn = false
    renderGate()
    expect(screen.queryByText('Inhalt der App')).not.toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: /Anmelden/ }).length).toBeGreaterThan(0)
    expect(screen.getByRole('heading', { name: 'AI News Digest' })).toBeInTheDocument()
  })

  it('refuses accounts without an app role', () => {
    authState.roles = ['offline_access']
    renderGate()
    expect(screen.getByText('Keine Berechtigung')).toBeInTheDocument()
    expect(screen.queryByText('Inhalt der App')).not.toBeInTheDocument()
  })

  it('lets signed-in users with a role through', () => {
    authState.roles = ['VIEWER']
    renderGate()
    expect(screen.getByText('Inhalt der App')).toBeInTheDocument()
  })
})

describe('session after a reload', () => {
  it('signs in again through Keycloak only if this tab was signed in, and not in a loop', async () => {
    const { shouldResumeSession, rememberSignedIn } = await import('./auth')
    sessionStorage.clear()
    expect(shouldResumeSession(1_000_000)).toBe(false)
    rememberSignedIn()
    expect(shouldResumeSession(1_000_000)).toBe(true)
    expect(shouldResumeSession(1_010_000)).toBe(false)
    expect(shouldResumeSession(1_040_001)).toBe(true)
  })
})
