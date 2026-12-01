import { zodResolver } from '@hookform/resolvers/zod'
import { Coins, Save } from 'lucide-react'
import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { useBudget, useCosts, useSaveBudget, type CostGrouping } from '@/api/queries'
import { useIsAdmin } from '@/app/auth'
import { ToneBadge } from '@/components/badges'
import { BudgetBar } from '@/components/BudgetBar'
import { Field, Suffix } from '@/components/forms'
import { describedBy, useErrorToast } from '@/lib/form-helpers'
import { EmptyState, ErrorState, PageHeader, Panel, TableSkeleton } from '@/components/states'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import { Table, TableBody, TableCell, TableFooter, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { firstOfMonthIso, formatNumber, formatUsd, todayIso } from '@/lib/format'

function budgetSchema(t: (key: string) => string) {
  return z.object({
    monthlyLimitUsd: z
      .string()
      .refine((value) => Number(value.replace(',', '.')) > 0, { message: t('validation.positiveNumber') }),
    warnPercent: z
      .string()
      .refine((value) => Number.isInteger(Number(value)) && Number(value) >= 1 && Number(value) <= 100, {
        message: t('validation.percent'),
      }),
  })
}

function BudgetPanel() {
  const { t } = useTranslation()
  const isAdmin = useIsAdmin()
  const budget = useBudget()
  const save = useSaveBudget()
  const showError = useErrorToast()
  const form = useForm<z.infer<ReturnType<typeof budgetSchema>>>({
    resolver: zodResolver(budgetSchema(t)),
    defaultValues: { monthlyLimitUsd: '', warnPercent: '' },
  })
  const { register, handleSubmit, reset, formState } = form

  useEffect(() => {
    if (budget.data)
      reset({
        monthlyLimitUsd: String(budget.data.monthlyLimitUsd ?? ''),
        warnPercent: String(budget.data.warnPercent ?? ''),
      })
  }, [budget.data, reset])

  return (
    <Panel
      title={t('costs.budget')}
      actions={
        budget.data?.source && (
          <ToneBadge tone="neutral">{t(`costs.source.${budget.data.source}`, budget.data.source)}</ToneBadge>
        )
      }
    >
      {budget.isLoading ? (
        <Skeleton className="h-24 w-full" />
      ) : budget.isError ? (
        <ErrorState error={budget.error} onRetry={() => void budget.refetch()} />
      ) : budget.data ? (
        <div className="grid gap-6 md:grid-cols-2">
          <div>
            <p className="mb-2 text-text-muted">{t('costs.spentIn', { month: budget.data.month?.slice(0, 7) })}</p>
            <BudgetBar budget={budget.data} />
          </div>
          <form
            noValidate
            onSubmit={handleSubmit((values) =>
              save.mutate(
                {
                  monthlyLimitUsd: Number(values.monthlyLimitUsd.replace(',', '.')),
                  warnPercent: Number(values.warnPercent),
                },
                {
                  onSuccess: () => toast.success(t('common.saved')),
                  onError: (error) => void showError(error),
                },
              ),
            )}
          >
            <fieldset disabled={!isAdmin || save.isPending} className="grid gap-4 sm:grid-cols-2">
              <Field id="monthlyLimitUsd" label={t('costs.limit')} error={formState.errors.monthlyLimitUsd?.message}>
                <div className="relative">
                  <Input
                    inputMode="decimal"
                    className="pr-12 tabular"
                    {...describedBy('monthlyLimitUsd', formState.errors.monthlyLimitUsd?.message)}
                    {...register('monthlyLimitUsd')}
                  />
                  <Suffix>USD</Suffix>
                </div>
              </Field>
              <Field id="warnPercent" label={t('costs.warnAt')} error={formState.errors.warnPercent?.message}>
                <div className="relative">
                  <Input
                    inputMode="numeric"
                    className="pr-8 tabular"
                    {...describedBy('warnPercent', formState.errors.warnPercent?.message)}
                    {...register('warnPercent')}
                  />
                  <Suffix>%</Suffix>
                </div>
              </Field>
              {isAdmin && (
                <div className="sm:col-span-2 sm:flex sm:justify-end">
                  <Button type="submit" disabled={save.isPending || !formState.isDirty}>
                    <Save aria-hidden="true" />
                    {save.isPending ? t('common.saving') : t('common.save')}
                  </Button>
                </div>
              )}
            </fieldset>
          </form>
        </div>
      ) : null}
    </Panel>
  )
}

export function CostsPage() {
  const { t } = useTranslation()
  const [from, setFrom] = useState(firstOfMonthIso())
  const [to, setTo] = useState(todayIso())
  const [groupBy, setGroupBy] = useState<CostGrouping>('topic')
  const report = useCosts(from, to, groupBy)
  const rows = report.data?.rows ?? []
  const total = report.data?.totalUsd ?? 0

  return (
    <>
      <PageHeader title={t('nav.costs')} description={t('costs.description')} />
      <div className="space-y-6">
        <BudgetPanel />
        <Panel title={t('costs.report')}>
          <div className="mb-4 flex flex-wrap items-end gap-3">
            <Field id="costs-from" label={t('runs.from')}>
              <Input
                id="costs-from"
                type="date"
                value={from}
                max={to}
                onChange={(event) => setFrom(event.target.value)}
              />
            </Field>
            <Field id="costs-to" label={t('runs.to')}>
              <Input id="costs-to" type="date" value={to} min={from} onChange={(event) => setTo(event.target.value)} />
            </Field>
            <Tabs value={groupBy} onValueChange={(value) => setGroupBy(value as CostGrouping)}>
              <TabsList aria-label={t('costs.groupBy')}>
                <TabsTrigger value="topic">{t('costs.byTopic')}</TabsTrigger>
                <TabsTrigger value="model">{t('costs.byModel')}</TabsTrigger>
                <TabsTrigger value="month">{t('costs.byMonth')}</TabsTrigger>
              </TabsList>
            </Tabs>
          </div>
          {report.isLoading ? (
            <TableSkeleton rows={3} />
          ) : report.isError ? (
            <ErrorState error={report.error} onRetry={() => void report.refetch()} />
          ) : rows.length === 0 ? (
            <EmptyState icon={Coins} title={t('costs.noCosts')} />
          ) : (
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>{t(`costs.key.${groupBy}`)}</TableHead>
                  <TableHead className="text-right">{t('costs.runs')}</TableHead>
                  <TableHead className="hidden text-right md:table-cell">{t('costs.calls')}</TableHead>
                  <TableHead className="hidden text-right lg:table-cell">{t('runs.tokens')}</TableHead>
                  <TableHead className="hidden text-right md:table-cell">{t('runs.searches')}</TableHead>
                  <TableHead className="text-right">{t('runs.cost')}</TableHead>
                  <TableHead className="hidden w-40 sm:table-cell">
                    <span className="sr-only">{t('costs.share')}</span>
                  </TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {rows.map((row) => {
                  const share = total > 0 ? ((row.costUsd ?? 0) / total) * 100 : 0
                  return (
                    <TableRow key={row.key}>
                      <TableCell className="font-medium">{row.key}</TableCell>
                      <TableCell className="text-right tabular">{formatNumber(row.runs)}</TableCell>
                      <TableCell className="hidden text-right tabular md:table-cell">
                        {formatNumber(row.calls)}
                      </TableCell>
                      <TableCell className="hidden text-right tabular lg:table-cell">
                        {formatNumber(row.inputTokens)} / {formatNumber(row.outputTokens)}
                      </TableCell>
                      <TableCell className="hidden text-right tabular md:table-cell">
                        {formatNumber(row.webSearches)}
                      </TableCell>
                      <TableCell className="text-right tabular">
                        {formatUsd(row.costUsd, 4)}
                        {(row.estimatedUsd ?? 0) > 0 && (
                          <span className="block text-xs text-warning-text">
                            {t('costs.estimatedPart', { amount: formatUsd(row.estimatedUsd, 4) })}
                          </span>
                        )}
                      </TableCell>
                      <TableCell className="hidden sm:table-cell">
                        <div className="h-1.5 overflow-hidden rounded-full bg-hover" aria-hidden="true">
                          <div className="h-full rounded-full bg-secondary" style={{ width: `${share}%` }} />
                        </div>
                      </TableCell>
                    </TableRow>
                  )
                })}
              </TableBody>
              <TableFooter>
                <TableRow>
                  <TableCell className="font-semibold">{t('costs.total')}</TableCell>
                  <TableCell className="text-right tabular">
                    {/* One run uses several models: summing runs per model would count it twice */}
                    {groupBy === 'model' ? '' : formatNumber(rows.reduce((sum, row) => sum + (row.runs ?? 0), 0))}
                  </TableCell>
                  <TableCell className="hidden md:table-cell" />
                  <TableCell className="hidden lg:table-cell" />
                  <TableCell className="hidden md:table-cell" />
                  <TableCell className="text-right font-semibold tabular">{formatUsd(total, 4)}</TableCell>
                  <TableCell className="hidden sm:table-cell" />
                </TableRow>
              </TableFooter>
            </Table>
          )}
        </Panel>
      </div>
    </>
  )
}
