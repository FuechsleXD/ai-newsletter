import { ChevronLeft, ChevronRight, PlayCircle, X } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { toast } from 'sonner'
import { useCancelRun, useRuns, useTopics, type RunFilter, type RunStatus } from '@/api/queries'
import { useIsAdmin } from '@/app/auth'
import { RunStatusBadge, TopicDot } from '@/components/badges'
import { RUN_STATUSES } from '@/lib/status'
import { ConfirmButton, Field, NativeSelect } from '@/components/forms'
import { useErrorToast } from '@/lib/form-helpers'
import { RunNowButton } from '@/components/RunNowButton'
import { EmptyState, ErrorState, PageHeader, TableSkeleton } from '@/components/states'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { formatDate, formatDateTime, formatDuration } from '@/lib/format'

const PAGE_SIZE = 20

/** Filters live in the address, so a filtered list can be bookmarked and shared. */
function useFilter(): [RunFilter, (change: Partial<RunFilter>) => void] {
  const [params, setParams] = useSearchParams()
  const filter: RunFilter = {
    topicId: params.get('topicId') ? Number(params.get('topicId')) : undefined,
    status: (params.get('status') as RunStatus | null) ?? undefined,
    from: params.get('from') ?? undefined,
    to: params.get('to') ?? undefined,
    page: Number(params.get('page') ?? 0),
    size: PAGE_SIZE,
  }
  const update = (change: Partial<RunFilter>) => {
    const next = { ...filter, page: 0, ...change }
    const result = new URLSearchParams()
    if (next.topicId) result.set('topicId', String(next.topicId))
    if (next.status) result.set('status', next.status)
    if (next.from) result.set('from', next.from)
    if (next.to) result.set('to', next.to)
    if (next.page) result.set('page', String(next.page))
    setParams(result, { replace: true })
  }
  return [filter, update]
}

export function CancelRunButton({ runId, onDone }: { runId: number; onDone?: () => void }) {
  const { t } = useTranslation()
  const cancel = useCancelRun()
  const showError = useErrorToast()
  if (!useIsAdmin()) return null
  return (
    <ConfirmButton
      title={t('runs.cancelTitle')}
      description={t('runs.cancelText')}
      confirmLabel={t('runs.cancel')}
      destructive
      onConfirm={() =>
        cancel.mutateAsync(runId).then(
          () => {
            toast.success(t('runs.cancelled'))
            onDone?.()
          },
          (error) => void showError(error),
        )
      }
      trigger={(open) => (
        <Button variant="outline" size="sm" onClick={open}>
          <X aria-hidden="true" />
          {t('runs.cancel')}
        </Button>
      )}
    />
  )
}

export function RunsPage() {
  const { t } = useTranslation()
  const [filter, update] = useFilter()
  const topics = useTopics()
  const hasRunning = (data?: { content?: { status?: string }[] }) =>
    data?.content?.some((run) => run.status === 'RUNNING')
  const runs = useRuns(filter, { refetchInterval: 10_000 })
  const page = runs.data?.page
  const filtered = Boolean(filter.topicId || filter.status || filter.from || filter.to)

  return (
    <>
      <PageHeader title={t('nav.runs')} description={t('runs.description')} actions={<RunNowButton />} />

      <div className="mb-4 grid gap-3 rounded-lg border border-border bg-surface p-4 sm:grid-cols-2 lg:grid-cols-[1fr_1fr_10rem_10rem_auto] lg:items-end">
        <Field id="filter-topic" label={t('runs.topic')}>
          <NativeSelect
            id="filter-topic"
            value={filter.topicId ?? ''}
            onChange={(event) => update({ topicId: event.target.value ? Number(event.target.value) : undefined })}
          >
            <option value="">{t('common.all')}</option>
            {(topics.data ?? []).map((topic) => (
              <option key={topic.id} value={topic.id}>
                {topic.name}
              </option>
            ))}
          </NativeSelect>
        </Field>
        <Field id="filter-status" label={t('runs.status')}>
          <NativeSelect
            id="filter-status"
            value={filter.status ?? ''}
            onChange={(event) => update({ status: (event.target.value || undefined) as RunStatus | undefined })}
          >
            <option value="">{t('common.all')}</option>
            {RUN_STATUSES.map((status) => (
              <option key={status} value={status}>
                {t(`runStatus.${status}`)}
              </option>
            ))}
          </NativeSelect>
        </Field>
        <Field id="filter-from" label={t('runs.from')}>
          <Input
            id="filter-from"
            type="date"
            value={filter.from ?? ''}
            onChange={(event) => update({ from: event.target.value || undefined })}
          />
        </Field>
        <Field id="filter-to" label={t('runs.to')}>
          <Input
            id="filter-to"
            type="date"
            value={filter.to ?? ''}
            onChange={(event) => update({ to: event.target.value || undefined })}
          />
        </Field>
        <Button
          variant="ghost"
          disabled={!filtered}
          onClick={() => update({ topicId: undefined, status: undefined, from: undefined, to: undefined })}
        >
          {t('common.resetFilter')}
        </Button>
      </div>

      {runs.isLoading ? (
        <TableSkeleton />
      ) : runs.isError ? (
        <ErrorState error={runs.error} onRetry={() => void runs.refetch()} />
      ) : (runs.data?.content ?? []).length === 0 ? (
        <EmptyState
          icon={PlayCircle}
          title={filtered ? t('runs.noMatch') : t('runs.emptyTitle')}
          text={filtered ? undefined : t('runs.emptyText')}
        />
      ) : (
        <>
          <div className="rounded-lg border border-border bg-surface">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>{t('runs.topic')}</TableHead>
                  <TableHead>{t('runs.started')}</TableHead>
                  <TableHead className="hidden lg:table-cell">{t('runs.period')}</TableHead>
                  <TableHead className="hidden xl:table-cell">{t('runs.duration')}</TableHead>
                  <TableHead>{t('runs.status')}</TableHead>
                  <TableHead className="text-right">
                    <span className="sr-only">{t('common.actions')}</span>
                  </TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {(runs.data?.content ?? []).map((run) => (
                  <TableRow key={run.id}>
                    <TableCell className="whitespace-normal">
                      <Link to={`/runs/${run.id}`} className="flex items-center gap-2 font-medium hover:underline">
                        <TopicDot id={run.topicId} />
                        {run.topicName}
                      </Link>
                      <span className="font-mono text-xs text-text-muted">#{run.id}</span>
                    </TableCell>
                    <TableCell className="text-text-muted tabular">{formatDateTime(run.startedAt)}</TableCell>
                    <TableCell className="hidden text-text-muted tabular lg:table-cell">
                      {formatDate(run.periodFrom)} – {formatDate(run.periodTo)}
                    </TableCell>
                    <TableCell className="hidden text-text-muted tabular xl:table-cell">
                      {run.finishedAt && run.startedAt
                        ? formatDuration(new Date(run.finishedAt).getTime() - new Date(run.startedAt).getTime())
                        : '–'}
                    </TableCell>
                    <TableCell>
                      <RunStatusBadge status={run.status} />
                    </TableCell>
                    <TableCell className="text-right">
                      {run.status === 'RUNNING' && <CancelRunButton runId={run.id!} />}
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
          {page && (page.totalPages ?? 0) > 1 && (
            <nav aria-label={t('common.pagination')} className="mt-4 flex items-center justify-between gap-2">
              <span className="text-text-muted">
                {t('common.pageOf', {
                  page: (page.number ?? 0) + 1,
                  total: page.totalPages,
                  count: page.totalElements,
                })}
              </span>
              <div className="flex gap-2">
                <Button
                  variant="outline"
                  size="sm"
                  disabled={(page.number ?? 0) === 0}
                  onClick={() => update({ page: (filter.page ?? 0) - 1 })}
                >
                  <ChevronLeft aria-hidden="true" />
                  {t('common.previous')}
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  disabled={(page.number ?? 0) + 1 >= (page.totalPages ?? 1)}
                  onClick={() => update({ page: (filter.page ?? 0) + 1 })}
                >
                  {t('common.next')}
                  <ChevronRight aria-hidden="true" />
                </Button>
              </div>
            </nav>
          )}
          {hasRunning(runs.data) && <p className="mt-2 text-xs text-text-muted">{t('runs.autoRefresh')}</p>}
        </>
      )}
    </>
  )
}
