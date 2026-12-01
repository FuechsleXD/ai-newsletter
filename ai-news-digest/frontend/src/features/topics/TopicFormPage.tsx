import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowLeft, Save } from 'lucide-react'
import { useEffect, useMemo } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useParams } from 'react-router'
import { toast } from 'sonner'
import { z } from 'zod'
import {
  useDeactivateTopic,
  useModels,
  useRecipients,
  useSaveTopic,
  useSchedules,
  useTopic,
  useTopicModels,
  useTopicRecipients,
} from '@/api/queries'
import { useIsAdmin } from '@/app/auth'
import { ActiveBadge, TopicDot } from '@/components/badges'
import { ConfirmButton, Field, NativeSelect } from '@/components/forms'
import { describedBy, useErrorToast } from '@/lib/form-helpers'
import { RunNowButton } from '@/components/RunNowButton'
import { ErrorState, PageHeader, Panel, TableSkeleton } from '@/components/states'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Input } from '@/components/ui/input'
import { Switch } from '@/components/ui/switch'
import { Textarea } from '@/components/ui/textarea'
import { formatUsd } from '@/lib/format'
import { useCostPerRun } from './costPerRun'

function schema(t: (key: string) => string) {
  return z
    .object({
      name: z.string().trim().min(1, t('validation.required')).max(200),
      description: z.string().max(2000).optional(),
      initialLookbackDays: z
        .string()
        .refine((value) => value === '' || (Number.isInteger(Number(value)) && Number(value) > 0), {
          message: t('validation.positiveInteger'),
        }),
      scheduleId: z.string().min(1, t('validation.required')),
      aggregatorModelId: z.string().min(1, t('validation.required')),
      modelIds: z.array(z.number()),
      recipientIds: z.array(z.number()),
      active: z.boolean(),
    })
    .superRefine((values, context) => {
      // Rules of the API (docs/05-api.md, "Validierung"), checked here already for quick feedback
      if (values.active && values.modelIds.length === 0) {
        context.addIssue({ code: 'custom', path: ['modelIds'], message: t('topics.needModel') })
      }
      if (values.active && values.recipientIds.length === 0) {
        context.addIssue({ code: 'custom', path: ['recipientIds'], message: t('topics.needRecipient') })
      }
    })
}

type Values = z.infer<ReturnType<typeof schema>>

export function TopicFormPage() {
  const { t } = useTranslation()
  const params = useParams()
  const id = params.id ? Number(params.id) : undefined
  const isNew = id === undefined
  const isAdmin = useIsAdmin()
  const navigate = useNavigate()
  const showError = useErrorToast()

  const topic = useTopic(id)
  const topicModels = useTopicModels(id)
  const topicRecipients = useTopicRecipients(id)
  const schedules = useSchedules()
  const models = useModels()
  const recipients = useRecipients()
  const save = useSaveTopic()
  const deactivate = useDeactivateTopic()
  const costPerRun = useCostPerRun()

  const researchModels = useMemo(
    () =>
      (models.data ?? []).filter(
        (model) => model.supportsWebSearch && (model.active || topicModels.data?.includes(model.id!)),
      ),
    [models.data, topicModels.data],
  )
  const aggregatorModels = useMemo(
    () =>
      (models.data ?? []).filter(
        (model) => model.supportsStructuredOutput && (model.active || model.id === topic.data?.aggregatorModelId),
      ),
    [models.data, topic.data],
  )
  const recipientOptions = useMemo(
    () =>
      (recipients.data ?? []).filter((recipient) => recipient.active || topicRecipients.data?.includes(recipient.id!)),
    [recipients.data, topicRecipients.data],
  )

  const form = useForm<Values>({
    resolver: zodResolver(schema(t)),
    defaultValues: {
      name: '',
      description: '',
      initialLookbackDays: '7',
      scheduleId: '',
      aggregatorModelId: '',
      modelIds: [],
      recipientIds: [],
      active: true,
    },
  })
  const { register, handleSubmit, control, reset, formState, setError } = form
  const errors = formState.errors

  const loaded = isNew || (topic.data && topicModels.data && topicRecipients.data)
  useEffect(() => {
    if (!isNew && topic.data && topicModels.data && topicRecipients.data) {
      reset({
        name: topic.data.name ?? '',
        description: topic.data.description ?? '',
        initialLookbackDays: topic.data.initialLookbackDays?.toString() ?? '',
        scheduleId: topic.data.scheduleId?.toString() ?? '',
        aggregatorModelId: topic.data.aggregatorModelId?.toString() ?? '',
        modelIds: topicModels.data,
        recipientIds: topicRecipients.data,
        active: topic.data.active ?? false,
      })
    }
  }, [isNew, topic.data, topicModels.data, topicRecipients.data, reset])

  // Defaults for a new topic: the first schedule and aggregator
  useEffect(() => {
    if (!isNew) return
    if (!form.getValues('scheduleId') && schedules.data?.[0]?.id)
      form.setValue('scheduleId', String(schedules.data[0].id))
    if (!form.getValues('aggregatorModelId') && aggregatorModels[0]?.id)
      form.setValue('aggregatorModelId', String(aggregatorModels[0].id))
  }, [isNew, schedules.data, aggregatorModels, form])

  const onSubmit = handleSubmit((values) => {
    save.mutate(
      {
        id,
        topic: {
          name: values.name.trim(),
          description: values.description?.trim() || undefined,
          initialLookbackDays: values.initialLookbackDays === '' ? undefined : Number(values.initialLookbackDays),
          scheduleId: Number(values.scheduleId),
          aggregatorModelId: Number(values.aggregatorModelId),
          active: topic.data?.active ?? false,
          version: topic.data?.version,
        },
        modelIds: values.modelIds,
        recipientIds: values.recipientIds,
        active: values.active,
      },
      {
        onSuccess: (saved) => {
          toast.success(t('common.saved'))
          if (isNew) navigate(`/topics/${saved.id}`, { replace: true })
          else {
            void topic.refetch()
            void topicModels.refetch()
            void topicRecipients.refetch()
          }
        },
        onError: (error) => {
          const fields = showError(error)
          for (const [field, message] of Object.entries(fields)) {
            if (field in form.getValues()) setError(field as keyof Values, { message })
          }
          if (!isNew) void topic.refetch()
        },
      },
    )
  })

  const failed = [topic, topicModels, topicRecipients, schedules, models, recipients].find((query) => query.isError)
  const readOnly = !isAdmin
  const title = isNew ? t('topics.create') : (topic.data?.name ?? t('nav.topics'))

  return (
    <>
      <Button variant="ghost" size="sm" asChild className="mb-2 -ml-2">
        <Link to="/topics">
          <ArrowLeft aria-hidden="true" />
          {t('nav.topics')}
        </Link>
      </Button>
      <PageHeader
        title={title}
        description={isNew ? t('topics.newDescription') : undefined}
        actions={
          !isNew &&
          topic.data && (
            <>
              <ActiveBadge active={topic.data.active} />
              {topic.data.active && <RunNowButton topicId={id} variant="outline" />}
              {isAdmin && topic.data.active && (
                <ConfirmButton
                  title={t('topics.deactivateTitle')}
                  description={t('topics.deactivateText', { name: topic.data.name })}
                  confirmLabel={t('common.deactivate')}
                  destructive
                  onConfirm={() =>
                    deactivate.mutateAsync(id!).then(
                      () => {
                        toast.success(t('common.deactivated'))
                        void topic.refetch()
                      },
                      (error) => void showError(error),
                    )
                  }
                  trigger={(open) => (
                    <Button variant="outline" onClick={open}>
                      {t('common.deactivate')}
                    </Button>
                  )}
                />
              )}
            </>
          )
        }
      />

      {failed ? (
        <ErrorState error={failed.error} onRetry={() => void failed.refetch()} />
      ) : !loaded ? (
        <TableSkeleton rows={6} />
      ) : (
        <form onSubmit={onSubmit} noValidate className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_18rem]">
          <fieldset disabled={readOnly || save.isPending} className="min-w-0 space-y-6">
            <Panel title={t('topics.sectionGeneral')}>
              <div className="space-y-4">
                <Field id="name" label={t('topics.name')} error={errors.name?.message}>
                  <Input {...describedBy('name', errors.name?.message)} {...register('name')} autoComplete="off" />
                </Field>
                <Field
                  id="description"
                  label={t('topics.descriptionLabel')}
                  hint={t('topics.descriptionHint')}
                  error={errors.description?.message}
                  optional
                >
                  <Textarea
                    rows={3}
                    {...describedBy('description', errors.description?.message, t('topics.descriptionHint'))}
                    {...register('description')}
                  />
                </Field>
                <Field
                  id="initialLookbackDays"
                  label={t('topics.lookback')}
                  hint={t('topics.lookbackHint')}
                  error={errors.initialLookbackDays?.message}
                  optional
                >
                  <Input
                    type="number"
                    min={1}
                    className="max-w-32"
                    {...describedBy(
                      'initialLookbackDays',
                      errors.initialLookbackDays?.message,
                      t('topics.lookbackHint'),
                    )}
                    {...register('initialLookbackDays')}
                  />
                </Field>
                <Controller
                  control={control}
                  name="active"
                  render={({ field }) => (
                    <div className="flex items-center gap-3">
                      <Switch id="active" checked={field.value} onCheckedChange={field.onChange} />
                      <label htmlFor="active">{t('topics.activeLabel')}</label>
                    </div>
                  )}
                />
              </div>
            </Panel>

            <Panel title={t('topics.sectionSchedule')}>
              <Field id="scheduleId" label={t('topics.schedule')} error={errors.scheduleId?.message}>
                <NativeSelect {...describedBy('scheduleId', errors.scheduleId?.message)} {...register('scheduleId')}>
                  <option value="">{t('common.choose')}</option>
                  {(schedules.data ?? []).map((schedule) => (
                    <option key={schedule.id} value={schedule.id}>
                      {schedule.name} ({schedule.cronExpression}, {schedule.timezone})
                    </option>
                  ))}
                </NativeSelect>
              </Field>
              <p className="mt-2 text-xs text-text-muted">
                <Link to="/schedules" className="underline underline-offset-2">
                  {t('topics.manageSchedules')}
                </Link>
              </p>
            </Panel>

            <Panel title={t('topics.sectionResearch')}>
              <p className="mb-3 text-text-muted">{t('topics.researchHint')}</p>
              <Controller
                control={control}
                name="modelIds"
                render={({ field }) => (
                  <CheckList
                    name="model"
                    items={researchModels.map((model) => ({
                      id: model.id!,
                      label: model.displayName ?? '',
                      detail: `${model.providerCode} · ${model.modelName}`,
                      inactive: !model.active,
                    }))}
                    value={field.value}
                    onChange={field.onChange}
                    empty={t('topics.noResearchModels')}
                  />
                )}
              />
              {errors.modelIds?.message && (
                <p role="alert" className="mt-2 text-xs font-medium text-error-text">
                  {errors.modelIds.message}
                </p>
              )}
            </Panel>

            <Panel title={t('topics.sectionAggregator')}>
              <Field
                id="aggregatorModelId"
                label={t('topics.aggregator')}
                hint={t('topics.aggregatorHint')}
                error={errors.aggregatorModelId?.message}
              >
                <NativeSelect
                  {...describedBy('aggregatorModelId', errors.aggregatorModelId?.message, t('topics.aggregatorHint'))}
                  {...register('aggregatorModelId')}
                >
                  <option value="">{t('common.choose')}</option>
                  {aggregatorModels.map((model) => (
                    <option key={model.id} value={model.id}>
                      {model.displayName} ({model.providerCode})
                    </option>
                  ))}
                </NativeSelect>
              </Field>
            </Panel>

            <Panel title={t('topics.sectionRecipients')}>
              <Controller
                control={control}
                name="recipientIds"
                render={({ field }) => (
                  <CheckList
                    name="recipient"
                    items={recipientOptions.map((recipient) => ({
                      id: recipient.id!,
                      label: recipient.displayName || recipient.email || '',
                      detail: recipient.displayName ? recipient.email : undefined,
                      inactive: !recipient.active,
                    }))}
                    value={field.value}
                    onChange={field.onChange}
                    empty={t('topics.noRecipients')}
                  />
                )}
              />
              {errors.recipientIds?.message && (
                <p role="alert" className="mt-2 text-xs font-medium text-error-text">
                  {errors.recipientIds.message}
                </p>
              )}
            </Panel>

            {isAdmin && (
              <div className="flex justify-end gap-2">
                <Button variant="outline" type="button" onClick={() => navigate('/topics')}>
                  {t('common.cancel')}
                </Button>
                <Button type="submit" disabled={save.isPending}>
                  <Save aria-hidden="true" />
                  {save.isPending ? t('common.saving') : t('common.save')}
                </Button>
              </div>
            )}
          </fieldset>

          <aside className="space-y-4">
            <div className="rounded-lg border border-border bg-surface p-4">
              <p className="flex items-center gap-2 text-text-muted">
                {id !== undefined && <TopicDot id={id} />}
                {t('topics.costPerRun')}
              </p>
              <p className="mt-1 text-xl font-semibold tabular">
                {topic.data?.name && costPerRun.has(topic.data.name)
                  ? formatUsd(costPerRun.get(topic.data.name), 4)
                  : '–'}
              </p>
              <p className="mt-1 text-xs text-text-muted">{t('topics.costPerRunHint')}</p>
            </div>
            {readOnly && <p className="rounded-lg bg-info-bg px-4 py-3 text-info-text">{t('common.readOnly')}</p>}
          </aside>
        </form>
      )}
    </>
  )
}

/** Multiple choice as a list of checkboxes (models, recipients). */
function CheckList({
  name,
  items,
  value,
  onChange,
  empty,
}: {
  name: string
  items: { id: number; label: string; detail?: string; inactive?: boolean }[]
  value: number[]
  onChange: (value: number[]) => void
  empty: string
}) {
  const { t } = useTranslation()
  if (items.length === 0) return <p className="text-text-muted">{empty}</p>
  return (
    <ul className="divide-y divide-border rounded-md border border-border">
      {items.map((item) => {
        const id = `${name}-${item.id}`
        const checked = value.includes(item.id)
        return (
          <li key={item.id} className="flex items-center gap-3 px-3 py-2.5">
            <Checkbox
              id={id}
              checked={checked}
              onCheckedChange={(next) =>
                onChange(next === true ? [...value, item.id] : value.filter((existing) => existing !== item.id))
              }
            />
            <label htmlFor={id} className="min-w-0 flex-1 cursor-pointer">
              <span className="font-medium">{item.label}</span>
              {item.inactive && <span className="ml-2 text-xs text-warning-text">({t('common.inactive')})</span>}
              {item.detail && <span className="block truncate font-mono text-xs text-text-muted">{item.detail}</span>}
            </label>
          </li>
        )
      })}
    </ul>
  )
}
