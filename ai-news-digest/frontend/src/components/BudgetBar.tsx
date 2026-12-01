import { useTranslation } from 'react-i18next'
import type { Budget } from '@/api/queries'
import { formatUsd } from '@/lib/format'
import { cn } from '@/lib/utils'

/** Budget bar: primary, from the warning threshold warning, at 100 % error (section 6). */
export function BudgetBar({ budget, compact = false }: { budget: Budget; compact?: boolean }) {
  const { t } = useTranslation()
  const percent = Math.min(100, Math.max(0, budget.spentPercent ?? 0))
  const color = budget.exhausted ? 'bg-error-text' : budget.warningReached ? 'bg-warning-text' : 'bg-primary'
  return (
    <div className="space-y-1.5">
      {!compact && (
        <div className="flex flex-wrap items-baseline justify-between gap-x-2">
          <span className="text-xl font-semibold whitespace-nowrap tabular">{formatUsd(budget.spentUsd)}</span>
          <span className="whitespace-nowrap text-text-muted tabular">
            {t('costs.ofLimit', { limit: formatUsd(budget.monthlyLimitUsd), percent: budget.spentPercent ?? 0 })}
          </span>
        </div>
      )}
      <progress className="sr-only" max={100} value={percent} aria-label={t('costs.budgetUsed')} />
      <div aria-hidden="true" className="h-2 overflow-hidden rounded-full bg-hover">
        <div className={cn('h-full rounded-full transition-all', color)} style={{ width: `${percent}%` }} />
      </div>
      {budget.exhausted ? (
        <p className="text-xs font-medium text-error-text">{t('costs.exhausted')}</p>
      ) : budget.warningReached ? (
        <p className="text-xs font-medium text-warning-text">{t('costs.warning', { percent: budget.warnPercent })}</p>
      ) : null}
    </div>
  )
}
