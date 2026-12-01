import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, data, type Schemas } from './client'

export type Topic = Schemas['TopicResponse']
export type TopicRequest = Schemas['TopicRequest']
export type Schedule = Schemas['ScheduleResponse']
export type ScheduleRequest = Schemas['ScheduleRequest']
export type Provider = Schemas['ProviderResponse']
export type ProviderRequest = Schemas['ProviderRequest']
export type Model = Schemas['ModelResponse']
export type ModelRequest = Schemas['ModelRequest']
export type Recipient = Schemas['RecipientResponse']
export type RecipientRequest = Schemas['RecipientRequest']
export type Run = Schemas['RunResponse']
export type RunStatus = NonNullable<Run['status']>
export type RunDetail = Schemas['RunDetailResponse']
export type Budget = Schemas['BudgetResponse']
export type CostReport = Schemas['CostReportResponse']
export type CostGrouping = 'topic' | 'model' | 'month'

/** Configuration lists are small; one large page instead of paging in the UI. */
const ALL = { page: 0, size: 200 }

export const keys = {
  topics: ['topics'] as const,
  topic: (id: number) => ['topics', id] as const,
  topicModels: (id: number) => ['topics', id, 'models'] as const,
  topicRecipients: (id: number) => ['topics', id, 'recipients'] as const,
  schedules: ['schedules'] as const,
  schedulePreview: (cron: string, timezone: string) => ['schedules', 'preview', cron, timezone] as const,
  providers: ['providers'] as const,
  models: ['models'] as const,
  recipients: ['recipients'] as const,
  runs: ['runs'] as const,
  run: (id: number) => ['runs', id] as const,
  budget: ['budget'] as const,
  costs: ['costs'] as const,
}

// --- Topics ---------------------------------------------------------------------------------

export function useTopics() {
  return useQuery({
    queryKey: keys.topics,
    queryFn: async () => data(await api.GET('/api/v1/topics', { params: { query: ALL } })).content ?? [],
  })
}

export function useTopic(id: number | undefined) {
  return useQuery({
    queryKey: keys.topic(id ?? 0),
    enabled: id !== undefined,
    queryFn: async () => data(await api.GET('/api/v1/topics/{id}', { params: { path: { id: id! } } })),
  })
}

export function useTopicModels(id: number | undefined) {
  return useQuery({
    queryKey: keys.topicModels(id ?? 0),
    enabled: id !== undefined,
    queryFn: async () =>
      data(await api.GET('/api/v1/topics/{id}/models', { params: { path: { id: id! } } })).modelIds ?? [],
  })
}

export function useTopicRecipients(id: number | undefined) {
  return useQuery({
    queryKey: keys.topicRecipients(id ?? 0),
    enabled: id !== undefined,
    queryFn: async () =>
      data(await api.GET('/api/v1/topics/{id}/recipients', { params: { path: { id: id! } } })).recipientIds ?? [],
  })
}

export interface TopicSave {
  id?: number
  topic: TopicRequest
  modelIds: number[]
  recipientIds: number[]
  /** Switch on after the assignments are stored (a new topic starts inactive, docs/05-api.md). */
  active: boolean
}

/**
 * Saves a topic in the order the API needs: topic (inactive while new), research models,
 * recipients, then switching it on with the version the assignments produced.
 */
export function useSaveTopic() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async ({ id, topic, modelIds, recipientIds, active }: TopicSave) => {
      let saved: Topic
      if (id === undefined) {
        saved = data(await api.POST('/api/v1/topics', { body: { ...topic, active: false } }))
      } else {
        const keepActive = active && topic.active
        saved = data(
          await api.PUT('/api/v1/topics/{id}', {
            params: { path: { id } },
            body: { ...topic, active: keepActive },
          }),
        )
      }
      const topicId = saved.id!
      await api.PUT('/api/v1/topics/{id}/models', { params: { path: { id: topicId } }, body: { modelIds } })
      await api.PUT('/api/v1/topics/{id}/recipients', {
        params: { path: { id: topicId } },
        body: { recipientIds },
      })
      const current = data(await api.GET('/api/v1/topics/{id}', { params: { path: { id: topicId } } }))
      if (active && !current.active) {
        return data(
          await api.PUT('/api/v1/topics/{id}', {
            params: { path: { id: topicId } },
            body: {
              name: current.name!,
              description: current.description,
              initialLookbackDays: current.initialLookbackDays,
              scheduleId: current.scheduleId!,
              aggregatorModelId: current.aggregatorModelId!,
              active: true,
              version: current.version,
            },
          }),
        )
      }
      return current
    },
    onSettled: () => client.invalidateQueries({ queryKey: keys.topics }),
  })
}

export function useDeactivateTopic() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async (id: number) =>
      data(await api.POST('/api/v1/topics/{id}/deactivate', { params: { path: { id } } })),
    onSettled: () => client.invalidateQueries({ queryKey: keys.topics }),
  })
}

export function useStartRun() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async (topicId: number) =>
      data(await api.POST('/api/v1/topics/{topicId}/runs', { params: { path: { topicId } } })),
    onSettled: () => client.invalidateQueries({ queryKey: keys.runs }),
  })
}

// --- Schedules ------------------------------------------------------------------------------

export function useSchedules() {
  return useQuery({
    queryKey: keys.schedules,
    queryFn: async () => data(await api.GET('/api/v1/schedules', { params: { query: ALL } })).content ?? [],
  })
}

export function useSchedulePreview(cron: string, timezone: string, enabled = true) {
  return useQuery({
    queryKey: keys.schedulePreview(cron, timezone),
    enabled: enabled && cron.trim().length > 0 && timezone.trim().length > 0,
    retry: false,
    staleTime: 60_000,
    queryFn: async () =>
      data(await api.GET('/api/v1/schedules/preview', { params: { query: { cron, timezone } } })).nextRuns ?? [],
  })
}

export function useSaveSchedule() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async ({ id, body }: { id?: number; body: ScheduleRequest }) =>
      id === undefined
        ? data(await api.POST('/api/v1/schedules', { body }))
        : data(await api.PUT('/api/v1/schedules/{id}', { params: { path: { id } }, body })),
    onSettled: () => {
      void client.invalidateQueries({ queryKey: keys.schedules })
      void client.invalidateQueries({ queryKey: keys.topics })
    },
  })
}

export function useDeleteSchedule() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async (id: number) => {
      await api.DELETE('/api/v1/schedules/{id}', { params: { path: { id } } })
    },
    onSettled: () => client.invalidateQueries({ queryKey: keys.schedules }),
  })
}

// --- Providers and models -------------------------------------------------------------------

export function useProviders() {
  return useQuery({
    queryKey: keys.providers,
    queryFn: async () => data(await api.GET('/api/v1/providers', { params: { query: ALL } })).content ?? [],
  })
}

export function useSaveProvider() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async ({ id, body }: { id: number; body: ProviderRequest }) =>
      data(await api.PUT('/api/v1/providers/{id}', { params: { path: { id } }, body })),
    onSettled: () => {
      void client.invalidateQueries({ queryKey: keys.providers })
      void client.invalidateQueries({ queryKey: keys.models })
    },
  })
}

export function useModels() {
  return useQuery({
    queryKey: keys.models,
    queryFn: async () => data(await api.GET('/api/v1/models', { params: { query: ALL } })).content ?? [],
  })
}

export function useSaveModel() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async ({ id, body }: { id?: number; body: ModelRequest }) =>
      id === undefined
        ? data(await api.POST('/api/v1/models', { body }))
        : data(await api.PUT('/api/v1/models/{id}', { params: { path: { id } }, body })),
    onSettled: () => client.invalidateQueries({ queryKey: keys.models }),
  })
}

export function useDeactivateModel() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async (id: number) =>
      data(await api.POST('/api/v1/models/{id}/deactivate', { params: { path: { id } } })),
    onSettled: () => client.invalidateQueries({ queryKey: keys.models }),
  })
}

// --- Recipients -----------------------------------------------------------------------------

export function useRecipients() {
  return useQuery({
    queryKey: keys.recipients,
    queryFn: async () => data(await api.GET('/api/v1/recipients', { params: { query: ALL } })).content ?? [],
  })
}

export function useSaveRecipient() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async ({ id, body }: { id?: number; body: RecipientRequest }) =>
      id === undefined
        ? data(await api.POST('/api/v1/recipients', { body }))
        : data(await api.PUT('/api/v1/recipients/{id}', { params: { path: { id } }, body })),
    onSettled: () => client.invalidateQueries({ queryKey: keys.recipients }),
  })
}

export function useDeactivateRecipient() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async (id: number) =>
      data(await api.POST('/api/v1/recipients/{id}/deactivate', { params: { path: { id } } })),
    onSettled: () => client.invalidateQueries({ queryKey: keys.recipients }),
  })
}

// --- Runs -----------------------------------------------------------------------------------

export interface RunFilter {
  topicId?: number
  status?: RunStatus
  from?: string
  to?: string
  page?: number
  size?: number
}

export function useRuns(filter: RunFilter, options: { refetchInterval?: number | false } = {}) {
  return useQuery({
    queryKey: [...keys.runs, filter],
    placeholderData: keepPreviousData,
    refetchInterval: options.refetchInterval,
    queryFn: async () =>
      data(
        await api.GET('/api/v1/runs', {
          params: {
            query: {
              topicId: filter.topicId,
              status: filter.status,
              from: filter.from || undefined,
              to: filter.to || undefined,
              page: filter.page ?? 0,
              size: filter.size ?? 20,
            },
          },
        }),
      ),
  })
}

export function useRun(id: number) {
  return useQuery({
    queryKey: keys.run(id),
    queryFn: async () => data(await api.GET('/api/v1/runs/{id}', { params: { path: { id } } })),
    // A running run changes; check again until it has finished
    refetchInterval: (query) => (query.state.data?.run?.status === 'RUNNING' ? 5000 : false),
  })
}

export function useCancelRun() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async (id: number) => data(await api.POST('/api/v1/runs/{id}/cancel', { params: { path: { id } } })),
    onSettled: () => client.invalidateQueries({ queryKey: keys.runs }),
  })
}

// --- Budget and costs -----------------------------------------------------------------------

export function useBudget() {
  return useQuery({
    queryKey: keys.budget,
    queryFn: async () => data(await api.GET('/api/v1/budget')),
  })
}

export function useSaveBudget() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async (body: Schemas['BudgetRequest']) => data(await api.PUT('/api/v1/budget', { body })),
    onSettled: () => client.invalidateQueries({ queryKey: keys.budget }),
  })
}

export function useCosts(from: string, to: string, groupBy: CostGrouping) {
  return useQuery({
    queryKey: [...keys.costs, from, to, groupBy],
    enabled: from.length === 10 && to.length === 10,
    placeholderData: keepPreviousData,
    queryFn: async () => data(await api.GET('/api/v1/costs', { params: { query: { from, to, groupBy } } })),
  })
}
