import { zodResolver } from '@hookform/resolvers/zod'
import { Mail, Pencil, Plus, UserX } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { toast } from 'sonner'
import { z } from 'zod'
import { useDeactivateRecipient, useRecipients, useSaveRecipient, type Recipient } from '@/api/queries'
import { useIsAdmin } from '@/app/auth'
import { ActiveBadge } from '@/components/badges'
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
import { Switch } from '@/components/ui/switch'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { formatDateTime } from '@/lib/format'

function schema(t: (key: string) => string) {
  return z.object({
    email: z.string().trim().min(1, t('validation.required')).max(320).email(t('validation.email')),
    displayName: z.string().max(200),
    active: z.boolean(),
  })
}
type Values = z.infer<ReturnType<typeof schema>>

function RecipientDialog({ recipient, open, onClose }: { recipient?: Recipient; open: boolean; onClose: () => void }) {
  const { t } = useTranslation()
  const save = useSaveRecipient()
  const showError = useErrorToast()
  const form = useForm<Values>({
    resolver: zodResolver(schema(t)),
    defaultValues: { email: '', displayName: '', active: true },
  })
  const { register, handleSubmit, reset, formState, setError, control } = form
  useEffect(() => {
    if (open)
      reset(
        recipient
          ? {
              email: recipient.email ?? '',
              displayName: recipient.displayName ?? '',
              active: recipient.active ?? false,
            }
          : { email: '', displayName: '', active: true },
      )
  }, [open, recipient, reset])

  return (
    <Dialog open={open} onOpenChange={(next) => !next && !save.isPending && onClose()}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{recipient ? t('recipients.edit') : t('recipients.create')}</DialogTitle>
          <DialogDescription>{t('recipients.dialogText')}</DialogDescription>
        </DialogHeader>
        <form
          id="recipient-form"
          noValidate
          className="space-y-4"
          onSubmit={handleSubmit((values) =>
            save.mutate(
              {
                id: recipient?.id,
                body: {
                  email: values.email.trim(),
                  displayName: values.displayName.trim() || undefined,
                  active: values.active,
                  version: recipient?.version,
                },
              },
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
          <Field id="recipient-email" label={t('recipients.email')} error={formState.errors.email?.message}>
            <Input
              type="email"
              autoComplete="off"
              placeholder="name@example.org"
              {...describedBy('recipient-email', formState.errors.email?.message)}
              {...register('email')}
            />
          </Field>
          <Field id="recipient-name" label={t('recipients.name')} optional>
            <Input {...describedBy('recipient-name')} {...register('displayName')} />
          </Field>
          <Controller
            control={control}
            name="active"
            render={({ field }) => (
              <div className="flex items-center gap-3">
                <Switch id="recipient-active" checked={field.value} onCheckedChange={field.onChange} />
                <label htmlFor="recipient-active">{t('common.active')}</label>
              </div>
            )}
          />
        </form>
        <DialogFooter>
          <Button variant="outline" onClick={onClose} disabled={save.isPending}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" form="recipient-form" disabled={save.isPending}>
            {save.isPending ? t('common.saving') : t('common.save')}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

export function RecipientsPage() {
  const { t } = useTranslation()
  const isAdmin = useIsAdmin()
  const recipients = useRecipients()
  const deactivate = useDeactivateRecipient()
  const showError = useErrorToast()
  const [editing, setEditing] = useState<Recipient>()
  const [open, setOpen] = useState(false)
  const openDialog = (recipient?: Recipient) => {
    setEditing(recipient)
    setOpen(true)
  }

  return (
    <>
      <PageHeader
        title={t('nav.recipients')}
        description={t('recipients.description')}
        actions={
          isAdmin && (
            <Button onClick={() => openDialog()}>
              <Plus aria-hidden="true" />
              {t('recipients.create')}
            </Button>
          )
        }
      />
      {recipients.isLoading ? (
        <TableSkeleton />
      ) : recipients.isError ? (
        <ErrorState error={recipients.error} onRetry={() => void recipients.refetch()} />
      ) : (recipients.data ?? []).length === 0 ? (
        <EmptyState
          icon={Mail}
          title={t('recipients.emptyTitle')}
          text={t('recipients.emptyText')}
          action={isAdmin && <Button onClick={() => openDialog()}>{t('recipients.create')}</Button>}
        />
      ) : (
        <div className="rounded-lg border border-border bg-surface">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{t('recipients.email')}</TableHead>
                <TableHead className="hidden lg:table-cell">{t('recipients.name')}</TableHead>
                <TableHead className="hidden xl:table-cell">{t('common.updatedAt')}</TableHead>
                <TableHead>{t('common.status')}</TableHead>
                <TableHead className="text-right">
                  <span className="sr-only">{t('common.actions')}</span>
                </TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {(recipients.data ?? []).map((recipient) => (
                <TableRow key={recipient.id}>
                  <TableCell className="font-medium">{recipient.email}</TableCell>
                  <TableCell className="hidden text-text-muted lg:table-cell">{recipient.displayName || '–'}</TableCell>
                  <TableCell className="hidden text-text-muted tabular xl:table-cell">
                    {formatDateTime(recipient.updatedAt)}
                  </TableCell>
                  <TableCell>
                    <ActiveBadge active={recipient.active} />
                  </TableCell>
                  <TableCell className="text-right">
                    {isAdmin && (
                      <div className="flex justify-end gap-1">
                        <Button
                          variant="ghost"
                          size="icon-sm"
                          onClick={() => openDialog(recipient)}
                          aria-label={t('common.editItem', { name: recipient.email })}
                        >
                          <Pencil />
                        </Button>
                        {recipient.active && (
                          <ConfirmButton
                            title={t('recipients.deactivateTitle')}
                            description={t('recipients.deactivateText', { email: recipient.email })}
                            confirmLabel={t('common.deactivate')}
                            destructive
                            onConfirm={() =>
                              deactivate.mutateAsync(recipient.id!).then(
                                () => toast.success(t('common.deactivated')),
                                (error) => void showError(error),
                              )
                            }
                            trigger={(openConfirm) => (
                              <Button
                                variant="ghost"
                                size="icon-sm"
                                onClick={openConfirm}
                                aria-label={t('common.deactivateItem', { name: recipient.email })}
                              >
                                <UserX />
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
        </div>
      )}
      <RecipientDialog recipient={editing} open={open} onClose={() => setOpen(false)} />
    </>
  )
}
