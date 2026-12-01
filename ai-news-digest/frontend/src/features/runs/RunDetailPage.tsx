import { ArrowLeft, Download, ExternalLink, FileText, Mail, Newspaper } from 'lucide-react'
import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router'
import { fetchWithToken } from '@/api/client'
import { useRun, type RunDetail } from '@/api/queries'
import { DeliveryBadge, NewsStatusBadge, ResultBadge, RunStatusBadge, ToneBadge, TopicDot } from '@/components/badges'
import { useErrorToast } from '@/lib/form-helpers'
import { EmptyState, ErrorState, PageHeader, Panel, TableSkeleton } from '@/components/states'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { formatDate, formatDateTime, formatDuration, formatNumber, formatUsd } from '@/lib/format'
import { CancelRunButton } from './RunsPage'

function Fact({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div>
      <dt className="text-xs text-text-muted">{label}</dt>
      <dd className="mt-0.5 font-medium tabular">{children}</dd>
    </div>
  )
}

export function RunDetailPage() {
  const { t } = useTranslation()
  const id = Number(useParams().id)
  const detail = useRun(id)
  const run = detail.data?.run

  return (
    <>
      <Button variant="ghost" size="sm" asChild className="mb-2 -ml-2">
        <Link to="/runs">
          <ArrowLeft aria-hidden="true" />
          {t('nav.runs')}
        </Link>
      </Button>
      {detail.isLoading ? (
        <TableSkeleton rows={6} />
      ) : detail.isError ? (
        <ErrorState error={detail.error} onRetry={() => void detail.refetch()} />
      ) : detail.data && run ? (
        <>
          <PageHeader
            title={`${run.topicName} · #${run.id}`}
            actions={
              <>
                <RunStatusBadge status={run.status} />
                {run.status === 'RUNNING' && <CancelRunButton runId={id} onDone={() => void detail.refetch()} />}
              </>
            }
          />
          <dl className="mb-6 grid gap-4 rounded-lg border border-border bg-surface p-4 sm:grid-cols-2 lg:grid-cols-5">
            <Fact label={t('runs.started')}>{formatDateTime(run.startedAt)}</Fact>
            <Fact label={t('runs.finished')}>{formatDateTime(run.finishedAt)}</Fact>
            <Fact label={t('runs.duration')}>
              {run.finishedAt && run.startedAt
                ? formatDuration(new Date(run.finishedAt).getTime() - new Date(run.startedAt).getTime())
                : '–'}
            </Fact>
            <Fact label={t('runs.period')}>
              {formatDate(run.periodFrom)} – {formatDate(run.periodTo)}
            </Fact>
            <Fact label={t('runs.totalCost')}>{formatUsd(detail.data.totalCostUsd, 4)}</Fact>
          </dl>
          {run.errorMessage && (
            <p role="alert" className="mb-6 rounded-lg bg-error-bg px-4 py-3 text-error-text">
              {run.errorMessage}
            </p>
          )}
          <Tabs defaultValue="results">
            <TabsList className="mb-4 flex-wrap">
              <TabsTrigger value="results">{t('runs.tabResults')}</TabsTrigger>
              <TabsTrigger value="news">
                {t('runs.tabNews')} ({detail.data.newsItems?.length ?? 0})
              </TabsTrigger>
              <TabsTrigger value="pdf">PDF</TabsTrigger>
              <TabsTrigger value="mail">{t('runs.tabMail')}</TabsTrigger>
              <TabsTrigger value="tech">{t('runs.tabTech')}</TabsTrigger>
            </TabsList>
            <TabsContent value="results">
              <Results detail={detail.data} />
            </TabsContent>
            <TabsContent value="news">
              <NewsItems detail={detail.data} />
            </TabsContent>
            <TabsContent value="pdf">
              <PdfPreview runId={id} available={run.pdfAvailable ?? false} />
            </TabsContent>
            <TabsContent value="mail">
              <MailPreview runId={id} detail={detail.data} />
            </TabsContent>
            <TabsContent value="tech">
              <Technical detail={detail.data} />
            </TabsContent>
          </Tabs>
        </>
      ) : null}
    </>
  )
}

function Results({ detail }: { detail: RunDetail }) {
  const { t } = useTranslation()
  const results = detail.results ?? []
  const aggregation = detail.aggregation
  return (
    <div className="space-y-4">
      <Panel title={t('runs.research')}>
        {results.length === 0 ? (
          <p className="text-text-muted">{t('runs.noResults')}</p>
        ) : (
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{t('runs.model')}</TableHead>
                <TableHead>{t('runs.status')}</TableHead>
                <TableHead className="text-right">{t('runs.tokens')}</TableHead>
                <TableHead className="hidden text-right lg:table-cell">{t('runs.searches')}</TableHead>
                <TableHead className="hidden text-right xl:table-cell">{t('runs.duration')}</TableHead>
                <TableHead className="text-right">{t('runs.cost')}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {results.map((result, index) => (
                <TableRow key={`${result.modelId}-${index}`}>
                  <TableCell className="whitespace-normal">
                    <span className="font-medium">{result.modelName}</span>
                    <span className="block font-mono text-xs text-text-muted">{result.providerCode}</span>
                    {result.errorMessage && (
                      <span className="block text-xs text-error-text">{result.errorMessage}</span>
                    )}
                  </TableCell>
                  <TableCell>
                    <ResultBadge status={result.status} />
                  </TableCell>
                  <TableCell className="text-right tabular">
                    {formatNumber(result.inputTokens)} / {formatNumber(result.outputTokens)}
                  </TableCell>
                  <TableCell className="hidden text-right tabular lg:table-cell">
                    {formatNumber(result.webSearches)}
                  </TableCell>
                  <TableCell className="hidden text-right tabular xl:table-cell">
                    {formatDuration(result.durationMs)}
                  </TableCell>
                  <TableCell className="text-right tabular">
                    {formatUsd(result.costUsd, 4)}
                    {result.costEstimated && (
                      <span className="block text-xs text-warning-text">{t('runs.estimated')}</span>
                    )}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </Panel>
      <Panel title={t('runs.aggregation')}>
        {aggregation ? (
          <dl className="grid gap-4 sm:grid-cols-4">
            <Fact label={t('runs.model')}>{aggregation.modelName}</Fact>
            <Fact label={t('runs.tokens')}>
              {formatNumber(aggregation.inputTokens)} / {formatNumber(aggregation.outputTokens)}
            </Fact>
            <Fact label={t('runs.duration')}>{formatDuration(aggregation.durationMs)}</Fact>
            <Fact label={t('runs.cost')}>
              {formatUsd(aggregation.costUsd, 4)}
              {aggregation.costEstimated && (
                <span className="ml-1 text-xs text-warning-text">({t('runs.estimated')})</span>
              )}
            </Fact>
          </dl>
        ) : (
          <p className="text-text-muted">
            {t('runs.noAggregation')}
            {detail.aggregatorModelName && ` (${detail.aggregatorModelName})`}
          </p>
        )}
      </Panel>
    </div>
  )
}

function NewsItems({ detail }: { detail: RunDetail }) {
  const { t } = useTranslation()
  const items = detail.newsItems ?? []
  if (items.length === 0) return <EmptyState icon={Newspaper} title={t('runs.noNews')} />
  return (
    <ul className="space-y-2">
      {items.map((item) => (
        <li key={item.id} className="rounded-lg border border-border bg-surface p-4">
          <div className="flex flex-wrap items-start justify-between gap-2">
            {/* Text from an AI model: rendered as text, the link opens without referrer (rule 3) */}
            <p className="font-medium">{item.headline}</p>
            <NewsStatusBadge status={item.status} />
          </div>
          {item.summary && <p className="mt-1 text-text-muted">{item.summary}</p>}
          <p className="mt-2 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-text-muted">
            <span>{item.modelName}</span>
            {item.publishedAt && <span>{formatDate(item.publishedAt)}</span>}
            {item.url && /^https?:\/\//i.test(item.url) && (
              <a
                href={item.url}
                target="_blank"
                rel="noopener noreferrer nofollow"
                className="inline-flex max-w-full items-center gap-1 truncate text-primary-text underline-offset-2 hover:underline"
              >
                <ExternalLink className="size-3 shrink-0" aria-hidden="true" />
                <span className="truncate">{new URL(item.url).hostname}</span>
              </a>
            )}
          </p>
        </li>
      ))}
    </ul>
  )
}

/** The PDF needs the token, so it comes as a blob and opens in a new tab or downloads. */
function PdfPreview({ runId, available }: { runId: number; available: boolean }) {
  const { t } = useTranslation()
  const showError = useErrorToast()
  const [busy, setBusy] = useState(false)
  if (!available) return <EmptyState icon={FileText} title={t('runs.noPdf')} />
  const load = async (download: boolean) => {
    setBusy(true)
    try {
      const blob = await (await fetchWithToken(`/api/v1/runs/${runId}/pdf`)).blob()
      const url = URL.createObjectURL(blob)
      if (download) {
        const link = document.createElement('a')
        link.href = url
        link.download = `digest-${runId}.pdf`
        link.click()
      } else {
        window.open(url, '_blank', 'noopener')
      }
      setTimeout(() => URL.revokeObjectURL(url), 60_000)
    } catch (error) {
      showError(error)
    } finally {
      setBusy(false)
    }
  }
  return (
    <div className="flex flex-wrap gap-2 rounded-lg border border-border bg-surface p-4">
      <Button onClick={() => void load(false)} disabled={busy}>
        <ExternalLink aria-hidden="true" />
        {t('runs.openPdf')}
      </Button>
      <Button variant="outline" onClick={() => void load(true)} disabled={busy}>
        <Download aria-hidden="true" />
        {t('runs.downloadPdf')}
      </Button>
    </div>
  )
}

/**
 * The mail as recipients see it, in a sandboxed frame without scripts or same-origin access
 * (the texts come from AI models, docs/05-api.md).
 */
function MailPreview({ runId, detail }: { runId: number; detail: RunDetail }) {
  const { t } = useTranslation()
  const [html, setHtml] = useState<string>()
  const [error, setError] = useState<unknown>()
  const hasDigest = Boolean(detail.aggregation)
  useEffect(() => {
    if (!hasDigest) return
    let cancelled = false
    fetchWithToken(`/api/v1/runs/${runId}/mail-preview`)
      .then((response) => response.text())
      .then((text) => !cancelled && setHtml(text))
      .catch((caught: unknown) => !cancelled && setError(caught))
    return () => {
      cancelled = true
    }
  }, [runId, hasDigest])

  const deliveries = detail.deliveries ?? []
  return (
    <div className="space-y-4">
      <Panel title={t('runs.deliveries')}>
        {deliveries.length === 0 ? (
          <p className="text-text-muted">{t('runs.noDeliveries')}</p>
        ) : (
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{t('recipients.email')}</TableHead>
                <TableHead>{t('runs.status')}</TableHead>
                <TableHead className="hidden sm:table-cell">{t('runs.sentAt')}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {deliveries.map((delivery) => (
                <TableRow key={delivery.recipientId}>
                  <TableCell>
                    {delivery.email}
                    {delivery.errorMessage && (
                      <span className="block text-xs text-error-text">{delivery.errorMessage}</span>
                    )}
                  </TableCell>
                  <TableCell>
                    <DeliveryBadge status={delivery.status} />
                  </TableCell>
                  <TableCell className="hidden text-text-muted tabular sm:table-cell">
                    {formatDateTime(delivery.sentAt)}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </Panel>
      {!hasDigest ? (
        <EmptyState icon={Mail} title={t('runs.noMail')} />
      ) : error ? (
        <ErrorState error={error} />
      ) : !html ? (
        <Skeleton className="h-96 w-full" />
      ) : (
        <iframe
          title={t('runs.mailPreview')}
          sandbox=""
          srcDoc={html}
          className="h-[75vh] w-full rounded-lg border border-border"
        />
      )}
    </div>
  )
}

function Technical({ detail }: { detail: RunDetail }) {
  const { t } = useTranslation()
  const run = detail.run!
  const results = detail.results ?? []
  const input =
    results.reduce((sum, result) => sum + (result.inputTokens ?? 0), 0) + (detail.aggregation?.inputTokens ?? 0)
  const output =
    results.reduce((sum, result) => sum + (result.outputTokens ?? 0), 0) + (detail.aggregation?.outputTokens ?? 0)
  return (
    <dl className="grid gap-4 rounded-lg border border-border bg-surface p-4 sm:grid-cols-2 lg:grid-cols-3">
      <Fact label={t('runs.runId')}>
        <span className="font-mono">{run.id}</span>
      </Fact>
      <Fact label={t('runs.topic')}>
        <span className="flex items-center gap-2">
          <TopicDot id={run.topicId} />
          <Link className="hover:underline" to={`/topics/${run.topicId}`}>
            {run.topicName}
          </Link>
        </span>
      </Fact>
      <Fact label={t('runs.promptVersion')}>
        <span className="font-mono">{run.promptVersion ?? '–'}</span>
      </Fact>
      <Fact label={t('runs.tokensTotal')}>
        {formatNumber(input)} / {formatNumber(output)}
      </Fact>
      <Fact label={t('runs.aggregator')}>{detail.aggregatorModelName ?? '–'}</Fact>
      <Fact label={t('runs.currency')}>
        <ToneBadge tone="neutral">{detail.currency ?? 'USD'}</ToneBadge>
      </Fact>
    </dl>
  )
}
