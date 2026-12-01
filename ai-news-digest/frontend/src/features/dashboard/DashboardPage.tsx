import { useQueries } from '@tanstack/react-query'
import { AlertTriangle, CalendarClock, Coins, PlayCircle } from 'lucide-react'
import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api, data } from '@/api/client'
import { keys, useBudget, useRuns, useSchedules, useTopics } from '@/api/queries'
import { RunStatusBadge, TopicDot } from '@/components/badges'
import { BudgetBar } from '@/components/BudgetBar'
import { RunNowButton } from '@/components/RunNowButton'
import { EmptyState, ErrorState, PageHeader, Panel, TableSkeleton } from '@/components/states'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { formatDateTime, todayIso } from '@/lib/format'

function StatCard({ icon: Icon, label, children }: { icon: typeof Coins; label: string; children: ReactNode }) {
  return (
    <div className="rounded-lg border border-border bg-surface p-4">
      <p className="mb-2 flex items-center gap-2 text-text-muted">
        <Icon className="size-4" aria-hidden="true" />
        {label}
      </p>
      {children}
    </div>
  )
}

/** Next scheduled run over all active topics, from the schedules' previews. */
function useNextRun() {
  const topics = useTopics()
  const schedules = useSchedules()
  const active = (topics.data ?? []).filter((topic) => topic.active)
  const scheduleIds = [...new Set(active.map((topic) => topic.scheduleId))]
  const used = (schedules.data ?? []).filter((schedule) => scheduleIds.includes(schedule.id))
  const previews = useQueries({
    queries: used.map((schedule) => ({
      queryKey: keys.schedulePreview(schedule.cronExpression ?? '', schedule.timezone ?? ''),
      staleTime: 60_000,
      queryFn: async () =>
        data(
          await api.GET('/api/v1/schedules/preview', {
            params: { query: { cron: schedule.cronExpression ?? '', timezone: schedule.timezone ?? '' } },
          }),
        ).nextRuns ?? [],
    })),
  })
  let next: { at: string; topics: string[] } | undefined
  used.forEach((schedule, index) => {
    const at = previews[index]?.data?.[0]
    if (!at) return
    const names = active.filter((topic) => topic.scheduleId === schedule.id).map((topic) => topic.name ?? '')
    if (!next || at < next.at) next = { at, topics: names }
    else if (at === next.at) next.topics.push(...names)
  })
  const loading = topics.isLoading || schedules.isLoading || previews.some((preview) => preview.isLoading)
  return { next, loading, activeCount: active.length }
}

export function DashboardPage() {
  const { t } = useTranslation()
  const budget = useBudget()
  const { next, loading: nextLoading, activeCount } = useNextRun()
  const failed = useRuns({ status: 'FAILED', from: todayIso(-6), size: 1 })
  const recent = useRuns({ size: 8 }, { refetchInterval: 15_000 })
  const failedCount = failed.data?.page?.totalElements ?? 0

  return (
    <>
      <PageHeader title={t('nav.dashboard')} description={t('dashboard.description')} actions={<RunNowButton />} />

      <div className="mb-6 grid gap-4 md:grid-cols-3">
        <StatCard icon={Coins} label={t('dashboard.costsThisMonth')}>
          {budget.isLoading ? (
            <Skeleton className="h-12 w-full" />
          ) : budget.data ? (
            <BudgetBar budget={budget.data} />
          ) : (
            <p className="text-text-muted">–</p>
          )}
        </StatCard>
        <StatCard icon={CalendarClock} label={t('dashboard.nextRun')}>
          {nextLoading ? (
            <Skeleton className="h-12 w-full" />
          ) : next ? (
            <>
              <p className="text-xl font-semibold tabular">{formatDateTime(next.at)}</p>
              <p className="truncate text-text-muted">{next.topics.join(', ')}</p>
            </>
          ) : (
            <p className="text-text-muted">{activeCount === 0 ? t('dashboard.noActiveTopics') : '–'}</p>
          )}
        </StatCard>
        <StatCard icon={AlertTriangle} label={t('dashboard.failedRuns')}>
          {failed.isLoading ? (
            <Skeleton className="h-12 w-full" />
          ) : (
            <>
              <p className={`text-xl font-semibold tabular ${failedCount > 0 ? 'text-error-text' : ''}`}>
                {failedCount}
              </p>
              <p className="text-text-muted">
                {failedCount > 0 ? (
                  <Link className="underline underline-offset-2 hover:text-text" to="/runs?status=FAILED">
                    {t('dashboard.showFailed')}
                  </Link>
                ) : (
                  t('dashboard.noFailures')
                )}
              </p>
            </>
          )}
        </StatCard>
      </div>

      <Panel
        title={t('dashboard.recentRuns')}
        actions={
          <Button variant="ghost" size="sm" asChild>
            <Link to="/runs">{t('dashboard.allRuns')}</Link>
          </Button>
        }
      >
        {recent.isLoading ? (
          <TableSkeleton rows={4} />
        ) : recent.isError ? (
          <ErrorState error={recent.error} onRetry={() => void recent.refetch()} />
        ) : (recent.data?.content ?? []).length === 0 ? (
          <EmptyState icon={PlayCircle} title={t('runs.emptyTitle')} text={t('runs.emptyText')} />
        ) : (
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{t('runs.topic')}</TableHead>
                <TableHead>{t('runs.started')}</TableHead>
                <TableHead>{t('runs.status')}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {(recent.data?.content ?? []).map((run) => (
                <TableRow key={run.id}>
                  <TableCell className="whitespace-normal">
                    <Link to={`/runs/${run.id}`} className="flex items-center gap-2 font-medium hover:underline">
                      <TopicDot id={run.topicId} />
                      {run.topicName}
                    </Link>
                  </TableCell>
                  <TableCell className="text-text-muted tabular">{formatDateTime(run.startedAt)}</TableCell>
                  <TableCell>
                    <RunStatusBadge status={run.status} />
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </Panel>
    </>
  )
}
