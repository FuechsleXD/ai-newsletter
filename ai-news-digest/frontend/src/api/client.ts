import createClient, { type Middleware } from 'openapi-fetch'
import type { components, paths } from './schema'

export type Schemas = components['schemas']

/** RFC 9457 problem details as the API sends them (docs/05-api.md, "Fehlerbehandlung"). */
export interface Problem {
  type?: string
  title?: string
  status: number
  detail?: string
  instance?: string
  traceId?: string
  errors?: { field: string; message: string }[]
}

/** A failed API call; carries the problem details and, for 429, the seconds until a retry. */
export class ApiError extends Error {
  readonly problem: Problem
  readonly retryAfterSeconds?: number

  constructor(problem: Problem, retryAfterSeconds?: number) {
    super(problem.detail ?? problem.title ?? `HTTP ${problem.status}`)
    this.name = 'ApiError'
    this.problem = problem
    this.retryAfterSeconds = retryAfterSeconds
  }

  get status() {
    return this.problem.status
  }

  /** Field errors by field name, for showing them next to the form fields. */
  fieldErrors(): Record<string, string> {
    const result: Record<string, string> = {}
    for (const error of this.problem.errors ?? []) {
      result[error.field] ??= error.message
    }
    return result
  }
}

type TokenSource = () => string | undefined
let tokenSource: TokenSource = () => undefined

/** The auth provider registers where the current access token comes from. */
export function setTokenSource(source: TokenSource) {
  tokenSource = source
}

export function accessToken() {
  return tokenSource()
}

const auth: Middleware = {
  onRequest({ request }) {
    const token = tokenSource()
    if (token) request.headers.set('Authorization', `Bearer ${token}`)
    return request
  },
}

export async function toApiError(response: Response): Promise<ApiError> {
  let problem: Problem = { status: response.status }
  try {
    const body: unknown = await response.clone().json()
    if (body && typeof body === 'object') problem = { ...(body as Problem), status: response.status }
  } catch {
    // not JSON (e.g. a proxy error page): keep the status only
  }
  const retryAfter = Number(response.headers.get('Retry-After'))
  return new ApiError(problem, Number.isFinite(retryAfter) && retryAfter > 0 ? retryAfter : undefined)
}

const errors: Middleware = {
  async onResponse({ response }) {
    if (!response.ok) throw await toApiError(response)
    return response
  },
}

/**
 * Typed client generated from the OpenAPI description (src/api/schema.d.ts, `npm run api:generate`).
 * Relative URLs: locally Vite forwards /api to the backend, in production Caddy does.
 * Paging parameters go as page=..&size=..&sort=.. (form style), as Spring expects them.
 */
export const api = createClient<paths>({
  baseUrl: typeof window === 'undefined' ? 'http://localhost' : window.location.origin,
  querySerializer: { array: { style: 'form', explode: true }, object: { style: 'form', explode: true } },
  // Looks up fetch on every call instead of once (tests replace it with a mock)
  fetch: (request) => globalThis.fetch(request),
})
api.use(auth, errors)

/** Returns the data of a successful call; errors were already thrown by the middleware. */
export function data<T>(result: { data?: T }): T {
  return result.data as T
}

/** Fetches a binary or HTML resource of the API with the token (PDF, mail preview). */
export async function fetchWithToken(path: string): Promise<Response> {
  const token = tokenSource()
  const response = await fetch(path, { headers: token ? { Authorization: `Bearer ${token}` } : {} })
  if (!response.ok) throw await toApiError(response)
  return response
}
