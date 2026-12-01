import type { TFunction } from 'i18next'
import { ApiError } from '@/api/client'

/**
 * Readable message for a failed call (docs/08-ui-design.md, section 8): the frontend translates by
 * status; the API's own text (German) is shown as detail only where it carries specifics, like a
 * conflict naming the affected topics.
 */
export function problemMessage(error: unknown, t: TFunction): { title: string; detail?: string; traceId?: string } {
  if (!(error instanceof ApiError)) {
    return { title: t('errors.network') }
  }
  const { status, detail, traceId } = error.problem
  const known: Record<number, string> = {
    400: 'errors.400',
    401: 'errors.401',
    403: 'errors.403',
    404: 'errors.404',
    409: 'errors.409',
    422: 'errors.422',
    429: 'errors.429',
  }
  const key = known[status] ?? (status >= 500 ? 'errors.500' : 'errors.unknown')
  const title =
    status === 429 && error.retryAfterSeconds
      ? t('errors.429wait', { minutes: Math.max(1, Math.ceil(error.retryAfterSeconds / 60)) })
      : t(key)
  // Server texts for 5xx are generic; for business errors they name the cause
  const showDetail = status >= 400 && status < 500 && status !== 401 && status !== 403
  return { title, detail: showDetail ? detail : undefined, traceId }
}
