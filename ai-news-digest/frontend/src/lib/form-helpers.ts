import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { ApiError } from '@/api/client'
import { problemMessage } from '@/lib/problem'

/** Props that connect a control with its hint or error for screen readers. */
export function describedBy(id: string, error?: string, hint?: string) {
  return {
    id,
    'aria-invalid': error ? true : undefined,
    'aria-describedby': error ? `${id}-error` : hint ? `${id}-hint` : undefined,
  }
}

/** Toast for a failed save; returns the field errors so the form can show them at the fields. */
export function useErrorToast() {
  const { t } = useTranslation()
  return (error: unknown): Record<string, string> => {
    const message = problemMessage(error, t)
    toast.error(message.title, {
      description: [message.detail, message.traceId && `${t('errors.traceId')}: ${message.traceId}`]
        .filter(Boolean)
        .join(' · '),
      duration: Infinity,
    })
    return error instanceof ApiError ? error.fieldErrors() : {}
  }
}
