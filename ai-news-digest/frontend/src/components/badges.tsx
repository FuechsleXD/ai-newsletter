import { useTranslation } from 'react-i18next'
import type { RunStatus } from '@/api/queries'
import { cn } from '@/lib/utils'

export type Tone = 'success' | 'warning' | 'error' | 'info' | 'neutral'

const TONES: Record<Tone, string> = {
  success: 'bg-success-bg text-success-text',
  warning: 'bg-warning-bg text-warning-text',
  error: 'bg-error-bg text-error-text',
  info: 'bg-info-bg text-info-text',
  neutral: 'border border-border bg-surface text-text-muted',
}

/** Colored badge that always carries text (color is never the only signal, section 9). */
export function ToneBadge({
  tone,
  children,
  className,
}: {
  tone: Tone
  children: React.ReactNode
  className?: string
}) {
  return (
    <span
      className={cn(
        'inline-flex items-center gap-1 rounded-sm px-2 py-0.5 text-xs font-medium whitespace-nowrap',
        TONES[tone],
        className,
      )}
    >
      {children}
    </span>
  )
}

const RUN_TONES: Record<RunStatus, Tone> = {
  RUNNING: 'info',
  COMPLETED: 'success',
  NO_NEWS: 'neutral',
  FAILED: 'error',
  SKIPPED_BUDGET: 'warning',
  CANCELLED: 'warning',
}

export function RunStatusBadge({ status }: { status: RunStatus | undefined }) {
  const { t } = useTranslation()
  if (!status) return null
  return <ToneBadge tone={RUN_TONES[status]}>{t(`runStatus.${status}`)}</ToneBadge>
}

export function ActiveBadge({ active }: { active: boolean | undefined }) {
  const { t } = useTranslation()
  return (
    <ToneBadge tone={active ? 'success' : 'neutral'}>{active ? t('common.active') : t('common.inactive')}</ToneBadge>
  )
}

const NEWS_TONES: Record<string, Tone> = {
  VALID: 'success',
  OUT_OF_PERIOD: 'warning',
  DUPLICATE_PREVIOUS: 'neutral',
  DUPLICATE_RUN: 'neutral',
  UNREACHABLE: 'error',
}

export function NewsStatusBadge({ status }: { status: string | undefined }) {
  const { t } = useTranslation()
  if (!status) return null
  return <ToneBadge tone={NEWS_TONES[status] ?? 'neutral'}>{t(`newsStatus.${status}`)}</ToneBadge>
}

const DELIVERY_TONES: Record<string, Tone> = { SENT: 'success', PENDING: 'info', FAILED: 'error' }

export function DeliveryBadge({ status }: { status: string | undefined }) {
  const { t } = useTranslation()
  if (!status) return null
  return <ToneBadge tone={DELIVERY_TONES[status] ?? 'neutral'}>{t(`deliveryStatus.${status}`)}</ToneBadge>
}

export function ResultBadge({ status }: { status: string | undefined }) {
  const { t } = useTranslation()
  if (!status) return null
  return <ToneBadge tone={status === 'SUCCEEDED' ? 'success' : 'error'}>{t(`resultStatus.${status}`)}</ToneBadge>
}

const TOPIC_DOTS = ['bg-topic-1', 'bg-topic-2', 'bg-topic-3', 'bg-topic-4', 'bg-topic-5', 'bg-topic-6']

/** Topic color as in the PDF; the name is always shown next to it. */
export function TopicDot({ id }: { id: number | undefined }) {
  const index = ((id ?? 1) - 1 + TOPIC_DOTS.length * 1000) % TOPIC_DOTS.length
  return <span aria-hidden="true" className={cn('inline-block size-2.5 shrink-0 rounded-full', TOPIC_DOTS[index])} />
}
