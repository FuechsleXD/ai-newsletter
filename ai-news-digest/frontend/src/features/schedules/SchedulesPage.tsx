import { zodResolver } from '@hookform/resolvers/zod'
import { CalendarClock, Pencil, Plus, Trash2 } from 'lucide-react'
import { useEffect, useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import {
  useDeleteSchedule,
  useSaveSchedule,
  useSchedulePreview,
  useSchedules,
  useTopics,
  type Schedule,
} from '@/api/queries'
import { useIsAdmin } from '@/app/auth'
import { ConfirmButton, Field } from '@/components/forms'
import { describedBy, useErrorToast } from '@/lib/form-helpers'
import { EmptyState, ErrorState, PageHeader, TableSkeleton } from '@/components/states'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { formatDateTime } from '@/lib/format'

function timeZones(): string[] {
  try {
    return Intl.supportedValuesOf('timeZone')
  } catch {
    return ['Europe/Berlin', 'UTC']
  }
}

function schema(t: (key: string) => string) {
  return z.object({
    name: z.string().trim().min(1, t('validation.required')).max(100),
    cronExpression: z.string().trim().min(1, t('validation.required')).max(100),
    timezone: z.string().trim().min(1, t('validation.required')).max(64),
  })
}
type Values = z.infer<ReturnType<typeof schema>>

/** Waits until typing pauses before asking the API for the preview. */
function useDebounced<T>(value: T, delay = 400): T {
  const [debounced, setDebounced] = useState(value)
  useEffect(() => {
    const timer = setTimeout(() => setDebounced(value), delay)
    return () => clearTimeout(timer)
  }, [value, delay])
  return debounced
}

function ScheduleDialog({ schedule, open, onClose }: { schedule?: Schedule; open: boolean; onClose: () => void }) {
  const { t } = useTranslation()
  const save = useSaveSchedule()
  const showError = useErrorToast()
  const form = useForm<Values>({
    resolver: zodResolver(schema(t)),
    defaultValues: { name: '', cronExpression: '0 0 7 * * MON', timezone: 'Europe/Berlin' },
  })
  const { register, handleSubmit, reset, formState, setError, control } = form

  useEffect(() => {
    if (open)
      reset(
        schedule
          ? {
              name: schedule.name ?? '',
              cronExpression: schedule.cronExpression ?? '',
              timezone: schedule.timezone ?? '',
            }
          : { name: '', cronExpression: '0 0 7 * * MON', timezone: 'Europe/Berlin' },
      )
  }, [open, schedule, reset])

  const cron = useDebounced(useWatch({ control, name: 'cronExpression' }) ?? '')
  const timezone = useDebounced(useWatch({ control, name: 'timezone' }) ?? '')
  const preview = useSchedulePreview(cron, timezone, open)

  return (
    <Dialog open={open} onOpenChange={(next) => !next && !save.isPending && onClose()}>
      <DialogContent className="sm:max-w-lg">
        <DialogHeader>
          <DialogTitle>{schedule ? t('schedules.edit') : t('schedules.create')}</DialogTitle>
          <DialogDescription>{t('schedules.dialogText')}</DialogDescription>
        </DialogHeader>
        <form
          id="schedule-form"
          noValidate
          className="space-y-4"
          onSubmit={handleSubmit((values) =>
            save.mutate(
              { id: schedule?.id, body: { ...values, version: schedule?.version } },
              {
                onSuccess: () => {
                  toast.success(t('common.saved'))
                  onClose()
                },
                onError: (error) => {
                  for (const [field, message] of Object.entries(showError(error))) {
                    if (field in values) setError(field as keyof Values, { message })
                  }
                },
              },
            ),
          )}
        >
          <Field id="schedule-name" label={t('schedules.name')} error={formState.errors.name?.message}>
            <Input {...describedBy('schedule-name', formState.errors.name?.message)} {...register('name')} />
          </Field>
          <Field
            id="schedule-cron"
            label={t('schedules.cron')}
            hint={t('schedules.cronHint')}
            error={formState.errors.cronExpression?.message}
          >
            <Input
              className="font-mono"
              spellCheck={false}
              {...describedBy('schedule-cron', formState.errors.cronExpression?.message, t('schedules.cronHint'))}
              {...register('cronExpression')}
            />
          </Field>
          <Field id="schedule-timezone" label={t('schedules.timezone')} error={formState.errors.timezone?.message}>
            <Input
              list="time-zones"
              {...describedBy('schedule-timezone', formState.errors.timezone?.message)}
              {...register('timezone')}
            />
            <datalist id="time-zones">
              {timeZones().map((zone) => (
                <option key={zone} value={zone}>
                  {zone}
                </option>
              ))}
            </datalist>
          </Field>
          <div className="rounded-md border border-border bg-background p-3" aria-live="polite">
            <p className="mb-1 text-xs font-medium text-text-muted">{t('schedules.preview')}</p>
            {preview.isFetching && !preview.data ? (
              <p className="text-text-muted">{t('common.loading')}</p>
            ) : preview.isError ? (
              <p className="text-error-text">{t('schedules.invalidCron')}</p>
            ) : (
              <ol className="space-y-0.5 font-mono text-xs tabular">
                {(preview.data ?? []).map((run) => (
                  <li key={run}>{formatDateTime(run)}</li>
                ))}
              </ol>
            )}
          </div>
        </form>
        <DialogFooter>
          <Button variant="outline" onClick={onClose} disabled={save.isPending}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" form="schedule-form" disabled={save.isPending}>
            {save.isPending ? t('common.saving') : t('common.save')}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

export function SchedulesPage() {
  const { t } = useTranslation()
  const isAdmin = useIsAdmin()
  const schedules = useSchedules()
  const topics = useTopics()
  const remove = useDeleteSchedule()
  const showError = useErrorToast()
  const [editing, setEditing] = useState<Schedule | undefined>()
  const [open, setOpen] = useState(false)

  const usedBy = (id: number | undefined) => (topics.data ?? []).filter((topic) => topic.scheduleId === id)
  const openDialog = (schedule?: Schedule) => {
    setEditing(schedule)
    setOpen(true)
  }

  return (
    <>
      <PageHeader
        title={t('nav.schedules')}
        description={t('schedules.description')}
        actions={
          isAdmin && (
            <Button onClick={() => openDialog()}>
              <Plus aria-hidden="true" />
              {t('schedules.create')}
            </Button>
          )
        }
      />
      {schedules.isLoading ? (
        <TableSkeleton />
      ) : schedules.isError ? (
        <ErrorState error={schedules.error} onRetry={() => void schedules.refetch()} />
      ) : (schedules.data ?? []).length === 0 ? (
        <EmptyState icon={CalendarClock} title={t('schedules.emptyTitle')} text={t('schedules.emptyText')} />
      ) : (
        <div className="rounded-lg border border-border bg-surface">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{t('schedules.name')}</TableHead>
                <TableHead>{t('schedules.cron')}</TableHead>
                <TableHead className="hidden lg:table-cell">{t('schedules.timezone')}</TableHead>
                <TableHead className="hidden xl:table-cell">{t('schedules.usedBy')}</TableHead>
                <TableHead className="text-right">
                  <span className="sr-only">{t('common.actions')}</span>
                </TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {(schedules.data ?? []).map((schedule) => {
                const topicsUsing = usedBy(schedule.id)
                return (
                  <TableRow key={schedule.id}>
                    <TableCell className="font-medium whitespace-normal">{schedule.name}</TableCell>
                    <TableCell className="font-mono text-xs">{schedule.cronExpression}</TableCell>
                    <TableCell className="hidden text-text-muted lg:table-cell">{schedule.timezone}</TableCell>
                    <TableCell className="hidden whitespace-normal text-text-muted xl:table-cell">
                      {topicsUsing.length === 0 ? '–' : topicsUsing.map((topic) => topic.name).join(', ')}
                    </TableCell>
                    <TableCell className="text-right">
                      {isAdmin && (
                        <div className="flex justify-end gap-1">
                          <Button
                            variant="ghost"
                            size="icon-sm"
                            onClick={() => openDialog(schedule)}
                            aria-label={t('common.editItem', { name: schedule.name })}
                          >
                            <Pencil />
                          </Button>
                          <ConfirmButton
                            title={t('schedules.deleteTitle')}
                            description={
                              topicsUsing.length > 0
                                ? t('schedules.deleteInUse', {
                                    topics: topicsUsing.map((topic) => topic.name).join(', '),
                                  })
                                : t('schedules.deleteText', { name: schedule.name })
                            }
                            confirmLabel={t('common.delete')}
                            destructive
                            onConfirm={() =>
                              remove.mutateAsync(schedule.id!).then(
                                () => toast.success(t('common.deleted')),
                                (error) => void showError(error),
                              )
                            }
                            trigger={(openConfirm) => (
                              <Button
                                variant="ghost"
                                size="icon-sm"
                                onClick={openConfirm}
                                aria-label={t('common.deleteItem', { name: schedule.name })}
                              >
                                <Trash2 />
                              </Button>
                            )}
                          />
                        </div>
                      )}
                    </TableCell>
                  </TableRow>
                )
              })}
            </TableBody>
          </Table>
        </div>
      )}
      <ScheduleDialog schedule={editing} open={open} onClose={() => setOpen(false)} />
    </>
  )
}
