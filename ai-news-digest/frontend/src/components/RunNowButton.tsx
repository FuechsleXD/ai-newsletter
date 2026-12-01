import { Play } from 'lucide-react'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'
import { useStartRun, useTopics } from '@/api/queries'
import { useIsAdmin } from '@/app/auth'
import { Field, NativeSelect } from '@/components/forms'
import { useErrorToast } from '@/lib/form-helpers'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'

/**
 * "Jetzt ausführen" (ADMIN): confirmation dialog, with a topic choice when no topic is given.
 * Starting a run costs money, hence always the confirmation (docs/07-frontend.md).
 */
export function RunNowButton({
  topicId,
  size = 'default',
  variant = 'default',
}: {
  topicId?: number
  size?: 'default' | 'sm'
  variant?: 'default' | 'outline'
}) {
  const { t } = useTranslation()
  const isAdmin = useIsAdmin()
  const topics = useTopics()
  const start = useStartRun()
  const navigate = useNavigate()
  const showError = useErrorToast()
  const [open, setOpen] = useState(false)
  const [chosen, setChosen] = useState<number | undefined>(topicId)

  if (!isAdmin) return null
  const activeTopics = (topics.data ?? []).filter((topic) => topic.active)
  const selected = chosen ?? topicId ?? activeTopics[0]?.id
  const topicName = topics.data?.find((topic) => topic.id === selected)?.name

  return (
    <>
      <Button size={size} variant={variant} onClick={() => setOpen(true)}>
        <Play aria-hidden="true" />
        {t('runs.runNow')}
      </Button>
      <Dialog open={open} onOpenChange={(next) => !start.isPending && setOpen(next)}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>{t('runs.runNowTitle')}</DialogTitle>
            <DialogDescription>{t('runs.runNowText')}</DialogDescription>
          </DialogHeader>
          {topicId === undefined ? (
            activeTopics.length === 0 ? (
              <p className="text-text-muted">{t('runs.noActiveTopic')}</p>
            ) : (
              <Field id="run-topic" label={t('runs.topic')}>
                <NativeSelect
                  id="run-topic"
                  value={selected}
                  onChange={(event) => setChosen(Number(event.target.value))}
                >
                  {activeTopics.map((topic) => (
                    <option key={topic.id} value={topic.id}>
                      {topic.name}
                    </option>
                  ))}
                </NativeSelect>
              </Field>
            )
          ) : (
            <p>
              {t('runs.topic')}: <strong>{topicName}</strong>
            </p>
          )}
          <DialogFooter>
            <Button variant="outline" onClick={() => setOpen(false)} disabled={start.isPending}>
              {t('common.cancel')}
            </Button>
            <Button
              disabled={selected === undefined || start.isPending}
              onClick={() => {
                if (selected === undefined) return
                start.mutate(selected, {
                  onSuccess: (started) => {
                    setOpen(false)
                    toast.success(t('runs.startedToast'))
                    if (started.runId) navigate(`/runs/${started.runId}`)
                  },
                  onError: (error) => {
                    setOpen(false)
                    showError(error)
                  },
                })
              }}
            >
              <Play aria-hidden="true" />
              {start.isPending ? t('runs.starting') : t('runs.start')}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </>
  )
}
