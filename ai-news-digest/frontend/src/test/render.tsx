import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { Toaster } from 'sonner'
import { setTokenSource } from '@/api/client'
import { AppRoutes } from '@/app/App'
import { TooltipProvider } from '@/components/ui/tooltip'
import { authState, tokenWithRoles } from './auth-mock'

/** Renders the app's routes at the given address, signed in with the given roles. */
export function renderApp(path: string, roles: string[] = ['ADMIN']) {
  authState.roles = roles
  setTokenSource(() => tokenWithRoles(roles))
  const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <TooltipProvider>
        <MemoryRouter initialEntries={[path]}>
          <AppRoutes />
        </MemoryRouter>
        <Toaster />
      </TooltipProvider>
    </QueryClientProvider>,
  )
}

export { tokenWithRoles }
