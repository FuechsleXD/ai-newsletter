import { zodResolver } from '@hookform/resolvers/zod'
import { Check, Cpu, KeyRound, Pencil, Plus, X } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Controller, useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import {
  useDeactivateModel,
  useModels,
  useProviders,
  useSaveModel,
  useSaveProvider,
  type Model,
  type Provider,
} from '@/api/queries'
import { useIsAdmin } from '@/app/auth'
import { ActiveBadge, ToneBadge } from '@/components/badges'
import { ConfirmButton, Field, NativeSelect, Suffix } from '@/components/forms'
import { describedBy, useErrorToast } from '@/lib/form-helpers'
import { EmptyState, ErrorState, PageHeader, Panel, TableSkeleton } from '@/components/states'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Switch } from '@/components/ui/switch'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { formatNumber, formatUsd } from '@/lib/format'

const toNumber = (value: string) => (value.trim() === '' ? undefined : Number(value.replace(',', '.')))
const isNumber = (value: string) => value.trim() === '' || Number.isFinite(Number(value.replace(',', '.')))
const text = (value: number | undefined | null) => (value === undefined || value === null ? '' : String(value))

// --- Providers ------------------------------------------------------------------------------

function ProviderDialog({ provider, onClose }: { provider?: Provider; onClose: () => void }) {
  const { t } = useTranslation()
  const save = useSaveProvider()
  const showError = useErrorToast()
  const form = useForm({
    defaultValues: { displayName: '', secretName: '', maxConcurrentCalls: '', active: true },
  })
  const { register, handleSubmit, reset, control } = form
  useEffect(() => {
    if (provider)
      reset({
        displayName: provider.displayName ?? '',
        secretName: provider.secretName ?? '',
        maxConcurrentCalls: text(provider.maxConcurrentCalls),
        active: provider.active ?? false,
      })
  }, [provider, reset])

  return (
    <Dialog open={provider !== undefined} onOpenChange={(next) => !next && !save.isPending && onClose()}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{t('models.editProvider', { name: provider?.code })}</DialogTitle>
          <DialogDescription>{t('models.providerText')}</DialogDescription>
        </DialogHeader>
        <form
          id="provider-form"
          noValidate
          className="space-y-4"
          onSubmit={handleSubmit((values) =>
            save.mutate(
              {
                id: provider!.id!,
                body: {
                  displayName: values.displayName.trim(),
                  secretName: values.secretName.trim(),
                  maxConcurrentCalls: toNumber(values.maxConcurrentCalls),
                  active: values.active,
                  version: provider!.version,
                },
              },
              {
                onSuccess: () => {
                  toast.success(t('common.saved'))
                  onClose()
                },
                onError: (error) => void showError(error),
              },
            ),
          )}
        >
          <Field id="provider-name" label={t('models.displayName')}>
            <Input id="provider-name" {...register('displayName', { required: true })} />
          </Field>
          <Field id="provider-secret" label={t('models.secretName')} hint={t('models.secretHint')}>
            <Input
              id="provider-secret"
              className="font-mono"
              spellCheck={false}
              {...register('secretName', { required: true })}
            />
          </Field>
          <Field id="provider-concurrency" label={t('models.maxConcurrent')} optional>
            <Input
              id="provider-concurrency"
              type="number"
              min={1}
              className="max-w-32"
              {...register('maxConcurrentCalls')}
            />
          </Field>
          <Controller
            control={control}
            name="active"
            render={({ field }) => (
              <div className="flex items-center gap-3">
                <Switch id="provider-active" checked={field.value} onCheckedChange={field.onChange} />
                <label htmlFor="provider-active">{t('common.active')}</label>
              </div>
            )}
          />
        </form>
        <DialogFooter>
          <Button variant="outline" onClick={onClose} disabled={save.isPending}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" form="provider-form" disabled={save.isPending}>
            {save.isPending ? t('common.saving') : t('common.save')}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

function ProvidersPanel() {
  const { t } = useTranslation()
  const isAdmin = useIsAdmin()
  const providers = useProviders()
  const [editing, setEditing] = useState<Provider>()
  return (
    <Panel title={t('models.providers')}>
      {providers.isLoading ? (
        <TableSkeleton rows={2} />
      ) : providers.isError ? (
        <ErrorState error={providers.error} onRetry={() => void providers.refetch()} />
      ) : (
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>{t('models.provider')}</TableHead>
              <TableHead className="hidden xl:table-cell">{t('models.secretName')}</TableHead>
              <TableHead>{t('models.key')}</TableHead>
              <TableHead className="hidden text-right lg:table-cell">{t('models.maxConcurrent')}</TableHead>
              <TableHead>{t('common.status')}</TableHead>
              <TableHead className="text-right">
                <span className="sr-only">{t('common.actions')}</span>
              </TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {(providers.data ?? []).map((provider) => (
              <TableRow key={provider.id}>
                <TableCell>
                  <span className="font-medium">{provider.displayName}</span>
                  <span className="block font-mono text-xs text-text-muted">{provider.code}</span>
                </TableCell>
                <TableCell className="hidden font-mono text-xs xl:table-cell">{provider.secretName}</TableCell>
                <TableCell>
                  {provider.secretPresent ? (
                    <ToneBadge tone="success">
                      <KeyRound className="size-3" aria-hidden="true" />
                      {t('models.keyPresent')}
                    </ToneBadge>
                  ) : (
                    <ToneBadge tone="warning">{t('models.keyMissing')}</ToneBadge>
                  )}
                </TableCell>
                <TableCell className="hidden text-right tabular lg:table-cell">
                  {provider.maxConcurrentCalls ?? '–'}
                </TableCell>
                <TableCell>
                  <ActiveBadge active={provider.active} />
                </TableCell>
                <TableCell className="text-right">
                  {isAdmin && (
                    <Button
                      variant="ghost"
                      size="icon-sm"
                      onClick={() => setEditing(provider)}
                      aria-label={t('common.editItem', { name: provider.displayName })}
                    >
                      <Pencil />
                    </Button>
                  )}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
      <ProviderDialog provider={editing} onClose={() => setEditing(undefined)} />
    </Panel>
  )
}

// --- Models ---------------------------------------------------------------------------------

function modelSchema(t: (key: string) => string) {
  const price = z.string().refine(isNumber, { message: t('validation.number') })
  return z
    .object({
      providerId: z.string().min(1, t('validation.required')),
      modelName: z.string().trim().min(1, t('validation.required')).max(200),
      displayName: z.string().trim().min(1, t('validation.required')).max(200),
      supportsWebSearch: z.boolean(),
      supportsStructuredOutput: z.boolean(),
      supportsTemperature: z.boolean(),
      temperature: price,
      maxOutputTokens: price,
      inputPricePerMtok: z
        .string()
        .min(1, t('validation.required'))
        .refine(isNumber, { message: t('validation.number') }),
      outputPricePerMtok: z
        .string()
        .min(1, t('validation.required'))
        .refine(isNumber, { message: t('validation.number') }),
      pricePerSearchCall: price,
      longContextThresholdTokens: price,
      longContextInputPricePerMtok: price,
      longContextOutputPricePerMtok: price,
      active: z.boolean(),
    })
    .superRefine((values, context) => {
      // Rules of the API (docs/05-api.md, "Validierung")
      if (values.supportsWebSearch && values.pricePerSearchCall.trim() === '')
        context.addIssue({ code: 'custom', path: ['pricePerSearchCall'], message: t('models.searchPriceNeeded') })
      const temperature = toNumber(values.temperature)
      if (temperature !== undefined && (temperature < 0 || temperature > 2))
        context.addIssue({ code: 'custom', path: ['temperature'], message: t('models.temperatureRange') })
      const longParts = [
        values.longContextThresholdTokens,
        values.longContextInputPricePerMtok,
        values.longContextOutputPricePerMtok,
      ]
      const filled = longParts.filter((part) => part.trim() !== '').length
      if (filled > 0 && filled < 3)
        context.addIssue({
          code: 'custom',
          path: ['longContextThresholdTokens'],
          message: t('models.longContextTogether'),
        })
    })
}
type ModelValues = z.infer<ReturnType<typeof modelSchema>>

const EMPTY_MODEL: ModelValues = {
  providerId: '',
  modelName: '',
  displayName: '',
  supportsWebSearch: true,
  supportsStructuredOutput: false,
  supportsTemperature: false,
  temperature: '',
  maxOutputTokens: '',
  inputPricePerMtok: '',
  outputPricePerMtok: '',
  pricePerSearchCall: '',
  longContextThresholdTokens: '',
  longContextInputPricePerMtok: '',
  longContextOutputPricePerMtok: '',
  active: true,
}

function ModelDialog({ model, open, onClose }: { model?: Model; open: boolean; onClose: () => void }) {
  const { t } = useTranslation()
  const providers = useProviders()
  const save = useSaveModel()
  const showError = useErrorToast()
  const form = useForm<ModelValues>({ resolver: zodResolver(modelSchema(t)), defaultValues: EMPTY_MODEL })
  const { register, handleSubmit, reset, control, formState, setError } = form
  const errors = formState.errors
  const supportsTemperature = useWatch({ control, name: 'supportsTemperature' })

  useEffect(() => {
    if (!open) return
    reset(
      model
        ? {
            providerId: text(model.providerId),
            modelName: model.modelName ?? '',
            displayName: model.displayName ?? '',
            supportsWebSearch: model.supportsWebSearch ?? false,
            supportsStructuredOutput: model.supportsStructuredOutput ?? false,
            supportsTemperature: model.supportsTemperature ?? false,
            temperature: text(model.temperature),
            maxOutputTokens: text(model.maxOutputTokens),
            inputPricePerMtok: text(model.inputPricePerMtok),
            outputPricePerMtok: text(model.outputPricePerMtok),
            pricePerSearchCall: text(model.pricePerSearchCall),
            longContextThresholdTokens: text(model.longContextThresholdTokens),
            longContextInputPricePerMtok: text(model.longContextInputPricePerMtok),
            longContextOutputPricePerMtok: text(model.longContextOutputPricePerMtok),
            active: model.active ?? false,
          }
        : { ...EMPTY_MODEL, providerId: text(providers.data?.[0]?.id) },
    )
  }, [open, model, providers.data, reset])

  const numberField = (
    name: keyof ModelValues,
    label: string,
    options: { suffix?: string; hint?: string; optional?: boolean } = {},
  ) => {
    const id = `model-${name}`
    const error = errors[name]?.message
    return (
      <Field id={id} label={label} hint={options.hint} error={error} optional={options.optional}>
        <div className="relative">
          <Input
            inputMode="decimal"
            className={options.suffix ? 'pr-16 tabular' : 'tabular'}
            {...describedBy(id, error, options.hint)}
            {...register(name)}
          />
          {options.suffix && <Suffix>{options.suffix}</Suffix>}
        </div>
      </Field>
    )
  }

  return (
    <Dialog open={open} onOpenChange={(next) => !next && !save.isPending && onClose()}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>{model ? t('models.edit') : t('models.create')}</DialogTitle>
          <DialogDescription>{t('models.dialogText')}</DialogDescription>
        </DialogHeader>
        <form
          id="model-form"
          noValidate
          className="space-y-5"
          onSubmit={handleSubmit((values) =>
            save.mutate(
              {
                id: model?.id,
                body: {
                  providerId: Number(values.providerId),
                  modelName: values.modelName.trim(),
                  displayName: values.displayName.trim(),
                  supportsWebSearch: values.supportsWebSearch,
                  supportsStructuredOutput: values.supportsStructuredOutput,
                  supportsTemperature: values.supportsTemperature,
                  temperature: values.supportsTemperature ? toNumber(values.temperature) : undefined,
                  maxOutputTokens: toNumber(values.maxOutputTokens),
                  inputPricePerMtok: toNumber(values.inputPricePerMtok)!,
                  outputPricePerMtok: toNumber(values.outputPricePerMtok)!,
                  pricePerSearchCall: toNumber(values.pricePerSearchCall),
                  longContextThresholdTokens: toNumber(values.longContextThresholdTokens),
                  longContextInputPricePerMtok: toNumber(values.longContextInputPricePerMtok),
                  longContextOutputPricePerMtok: toNumber(values.longContextOutputPricePerMtok),
                  active: values.active,
                  version: model?.version,
                },
              },
              {
                onSuccess: () => {
                  toast.success(t('common.saved'))
                  onClose()
                },
                onError: (error) => {
                  for (const [field, message] of Object.entries(showError(error))) {
                    if (field in values) setError(field as keyof ModelValues, { message })
                  }
                },
              },
            ),
          )}
        >
          <div className="grid gap-4 sm:grid-cols-2">
            <Field
              id="model-provider"
              label={t('models.provider')}
              hint={model ? t('models.fixedAfterCreate') : undefined}
            >
              <NativeSelect id="model-provider" disabled={model !== undefined} {...register('providerId')}>
                {(providers.data ?? []).map((provider) => (
                  <option key={provider.id} value={provider.id}>
                    {provider.displayName}
                  </option>
                ))}
              </NativeSelect>
            </Field>
            <Field id="model-modelName" label={t('models.modelId')} error={errors.modelName?.message}>
              <Input
                className="font-mono"
                spellCheck={false}
                disabled={model !== undefined}
                {...describedBy('model-modelName', errors.modelName?.message)}
                {...register('modelName')}
              />
            </Field>
            <Field id="model-displayName" label={t('models.displayName')} error={errors.displayName?.message}>
              <Input {...describedBy('model-displayName', errors.displayName?.message)} {...register('displayName')} />
            </Field>
            {numberField('maxOutputTokens', t('models.maxTokens'), { optional: true })}
          </div>

          <fieldset className="space-y-2">
            <legend className="mb-2 font-medium">{t('models.capabilities')}</legend>
            {(['supportsWebSearch', 'supportsStructuredOutput', 'supportsTemperature'] as const).map((name) => (
              <Controller
                key={name}
                control={control}
                name={name}
                render={({ field }) => (
                  <div className="flex items-center gap-3">
                    <Checkbox
                      id={`model-${name}`}
                      checked={field.value}
                      onCheckedChange={(next) => field.onChange(next === true)}
                    />
                    <label htmlFor={`model-${name}`}>{t(`models.${name}`)}</label>
                  </div>
                )}
              />
            ))}
          </fieldset>
          {supportsTemperature && (
            <div className="max-w-48">
              {numberField('temperature', t('models.temperature'), { hint: '0 – 2', optional: true })}
            </div>
          )}

          <fieldset className="grid gap-4 sm:grid-cols-3">
            <legend className="mb-2 font-medium sm:col-span-3">{t('models.prices')}</legend>
            {numberField('inputPricePerMtok', t('models.inputPrice'), { suffix: 'USD/MTok' })}
            {numberField('outputPricePerMtok', t('models.outputPrice'), { suffix: 'USD/MTok' })}
            {numberField('pricePerSearchCall', t('models.searchPrice'), { suffix: 'USD' })}
          </fieldset>

          <fieldset className="grid gap-4 sm:grid-cols-3">
            <legend className="mb-1 font-medium sm:col-span-3">{t('models.longContext')}</legend>
            <p className="-mt-2 text-xs text-text-muted sm:col-span-3">{t('models.longContextHint')}</p>
            {numberField('longContextThresholdTokens', t('models.threshold'), { suffix: 'Tokens', optional: true })}
            {numberField('longContextInputPricePerMtok', t('models.inputPrice'), {
              suffix: 'USD/MTok',
              optional: true,
            })}
            {numberField('longContextOutputPricePerMtok', t('models.outputPrice'), {
              suffix: 'USD/MTok',
              optional: true,
            })}
          </fieldset>

          <Controller
            control={control}
            name="active"
            render={({ field }) => (
              <div className="flex items-center gap-3">
                <Switch id="model-active" checked={field.value} onCheckedChange={field.onChange} />
                <label htmlFor="model-active">{t('common.active')}</label>
              </div>
            )}
          />
        </form>
        <DialogFooter>
          <Button variant="outline" onClick={onClose} disabled={save.isPending}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" form="model-form" disabled={save.isPending}>
            {save.isPending ? t('common.saving') : t('common.save')}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

function Capability({ on, label }: { on: boolean | undefined; label: string }) {
  return (
    <span
      className={`inline-flex items-center gap-1 text-xs ${on ? 'text-success-text' : 'text-text-muted line-through'}`}
    >
      {on ? <Check className="size-3" aria-hidden="true" /> : <X className="size-3" aria-hidden="true" />}
      {label}
    </span>
  )
}

export function ModelsPage() {
  const { t } = useTranslation()
  const isAdmin = useIsAdmin()
  const models = useModels()
  const deactivate = useDeactivateModel()
  const showError = useErrorToast()
  const [editing, setEditing] = useState<Model>()
  const [open, setOpen] = useState(false)
  const openDialog = (model?: Model) => {
    setEditing(model)
    setOpen(true)
  }

  return (
    <>
      <PageHeader title={t('nav.models')} description={t('models.description')} />
      <div className="space-y-6">
        <ProvidersPanel />
        <Panel
          title={t('models.models')}
          actions={
            isAdmin && (
              <Button size="sm" onClick={() => openDialog()}>
                <Plus aria-hidden="true" />
                {t('models.create')}
              </Button>
            )
          }
        >
          {models.isLoading ? (
            <TableSkeleton />
          ) : models.isError ? (
            <ErrorState error={models.error} onRetry={() => void models.refetch()} />
          ) : (models.data ?? []).length === 0 ? (
            <EmptyState icon={Cpu} title={t('models.emptyTitle')} text={t('models.emptyText')} />
          ) : (
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>{t('models.model')}</TableHead>
                  <TableHead className="hidden xl:table-cell">{t('models.capabilities')}</TableHead>
                  <TableHead className="hidden text-right lg:table-cell">{t('models.inputPrice')}</TableHead>
                  <TableHead className="hidden text-right lg:table-cell">{t('models.outputPrice')}</TableHead>
                  <TableHead className="hidden text-right xl:table-cell">{t('models.searchPrice')}</TableHead>
                  <TableHead>{t('common.status')}</TableHead>
                  <TableHead className="text-right">
                    <span className="sr-only">{t('common.actions')}</span>
                  </TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {(models.data ?? []).map((model) => (
                  <TableRow key={model.id}>
                    <TableCell>
                      <span className="font-medium">{model.displayName}</span>
                      <span className="block font-mono text-xs text-text-muted">
                        {model.providerCode} · {model.modelName}
                      </span>
                    </TableCell>
                    <TableCell className="hidden xl:table-cell">
                      <div className="flex flex-col gap-0.5">
                        <Capability on={model.supportsWebSearch} label={t('models.webSearch')} />
                        <Capability on={model.supportsStructuredOutput} label={t('models.structuredOutput')} />
                        <Capability on={model.supportsTemperature} label={t('models.temperature')} />
                      </div>
                    </TableCell>
                    <TableCell className="hidden text-right tabular lg:table-cell">
                      {formatUsd(model.inputPricePerMtok, 4)}
                    </TableCell>
                    <TableCell className="hidden text-right tabular lg:table-cell">
                      {formatUsd(model.outputPricePerMtok, 4)}
                    </TableCell>
                    <TableCell className="hidden text-right tabular xl:table-cell">
                      {model.pricePerSearchCall !== undefined && model.pricePerSearchCall !== null
                        ? formatUsd(model.pricePerSearchCall, 4)
                        : '–'}
                      {model.maxOutputTokens && (
                        <span className="block text-xs text-text-muted">
                          max {formatNumber(model.maxOutputTokens)} Tok.
                        </span>
                      )}
                    </TableCell>
                    <TableCell>
                      <ActiveBadge active={model.active} />
                    </TableCell>
                    <TableCell className="text-right">
                      {isAdmin && (
                        <div className="flex justify-end gap-1">
                          <Button
                            variant="ghost"
                            size="icon-sm"
                            onClick={() => openDialog(model)}
                            aria-label={t('common.editItem', { name: model.displayName })}
                          >
                            <Pencil />
                          </Button>
                          {model.active && (
                            <ConfirmButton
                              title={t('models.deactivateTitle')}
                              description={t('models.deactivateText', { name: model.displayName })}
                              confirmLabel={t('common.deactivate')}
                              destructive
                              onConfirm={() =>
                                deactivate.mutateAsync(model.id!).then(
                                  () => toast.success(t('common.deactivated')),
                                  (error) => void showError(error),
                                )
                              }
                              trigger={(openConfirm) => (
                                <Button
                                  variant="ghost"
                                  size="icon-sm"
                                  onClick={openConfirm}
                                  aria-label={t('common.deactivateItem', { name: model.displayName })}
                                >
                                  <X />
                                </Button>
                              )}
                            />
                          )}
                        </div>
                      )}
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          )}
        </Panel>
      </div>
      <ModelDialog model={editing} open={open} onClose={() => setOpen(false)} />
    </>
  )
}
