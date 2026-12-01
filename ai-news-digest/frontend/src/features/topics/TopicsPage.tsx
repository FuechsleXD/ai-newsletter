import { Pencil, Plus, Tags } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { useTopics } from '@/api/queries'
import { useIsAdmin } from '@/app/auth'
import { ActiveBadge, TopicDot } from '@/components/badges'
import { RunNowButton } from '@/components/RunNowButton'
import { EmptyState, ErrorState, PageHeader, TableSkeleton } from '@/components/states'
import { Button } from '@/components/ui/button'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { formatUsd } from '@/lib/format'
import { useCostPerRun } from './costPerRun'

export function TopicsPage() {
  const { t } = useTranslation()
  const isAdmin = useIsAdmin()
  const topics = useTopics()
  const costPerRun = useCostPerRun()

  return (
    <>
      <PageHeader
        title={t('nav.topics')}
        description={t('topics.description')}
        actions={
          isAdmin && (
            <Button asChild>
              <Link to="/topics/new">
                <Plus aria-hidden="true" />
                {t('topics.create')}
              </Link>
            </Button>
          )
        }
      />
      {topics.isLoading ? (
        <TableSkeleton />
      ) : topics.isError ? (
        <ErrorState error={topics.error} onRetry={() => void topics.refetch()} />
      ) : (topics.data ?? []).length === 0 ? (
        <EmptyState
          icon={Tags}
          title={t('topics.emptyTitle')}
          text={t('topics.emptyText')}
          action={
            isAdmin && (
              <Button asChild>
                <Link to="/topics/new">{t('topics.create')}</Link>
              </Button>
            )
          }
        />
      ) : (
        <div className="rounded-lg border border-border bg-surface">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{t('topics.name')}</TableHead>
                <TableHead className="hidden lg:table-cell">{t('topics.schedule')}</TableHead>
                <TableHead className="hidden xl:table-cell">{t('topics.aggregator')}</TableHead>
                <TableHead className="hidden text-right md:table-cell">{t('topics.costPerRun')}</TableHead>
                <TableHead>{t('common.status')}</TableHead>
                <TableHead className="text-right">
                  <span className="sr-only">{t('common.actions')}</span>
                </TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {(topics.data ?? []).map((topic) => (
                <TableRow key={topic.id}>
                  <TableCell className="whitespace-normal">
                    <Link to={`/topics/${topic.id}`} className="flex items-center gap-2 font-medium hover:underline">
                      <TopicDot id={topic.id} />
                      {topic.name}
                    </Link>
                    {topic.description && (
                      <p className="mt-0.5 line-clamp-2 max-w-md text-xs text-text-muted">{topic.description}</p>
                    )}
                  </TableCell>
                  <TableCell className="hidden text-text-muted lg:table-cell">{topic.scheduleName}</TableCell>
                  <TableCell className="hidden text-text-muted xl:table-cell">{topic.aggregatorModelName}</TableCell>
                  <TableCell className="hidden text-right tabular md:table-cell">
                    {costPerRun.has(topic.name ?? '') ? formatUsd(costPerRun.get(topic.name ?? ''), 4) : '–'}
                  </TableCell>
                  <TableCell>
                    <ActiveBadge active={topic.active} />
                  </TableCell>
                  <TableCell className="text-right">
                    <div className="flex justify-end gap-2">
                      {topic.active && <RunNowButton topicId={topic.id} size="sm" variant="outline" />}
                      <Button variant="ghost" size="icon-sm" asChild>
                        <Link to={`/topics/${topic.id}`} aria-label={t('common.editItem', { name: topic.name })}>
                          <Pencil />
                        </Link>
                      </Button>
                    </div>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </div>
      )}
    </>
  )
}
