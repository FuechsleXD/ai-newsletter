import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import type { Schemas } from '@/api/client'

/** Test data only (example.test addresses, invented prices). */
export const fixtures = {
  topic: {
    id: 1,
    name: 'KI-News',
    description: 'Neues zu KI',
    initialLookbackDays: 7,
    scheduleId: 3,
    scheduleName: 'Montags',
    aggregatorModelId: 11,
    aggregatorModelName: 'Aggregator',
    active: true,
    version: 4,
  } satisfies Schemas['TopicResponse'],
  schedule: {
    id: 3,
    name: 'Montags',
    cronExpression: '0 0 7 * * MON',
    timezone: 'Europe/Berlin',
    version: 0,
  } satisfies Schemas['ScheduleResponse'],
  models: [
    {
      id: 10,
      providerId: 1,
      providerCode: 'ANTHROPIC',
      modelName: 'research-model',
      displayName: 'Rechercheur',
      supportsWebSearch: true,
      supportsStructuredOutput: false,
      supportsTemperature: false,
      inputPricePerMtok: 1,
      outputPricePerMtok: 2,
      pricePerSearchCall: 0.01,
      active: true,
      version: 0,
    },
    {
      id: 11,
      providerId: 1,
      providerCode: 'ANTHROPIC',
      modelName: 'aggregator-model',
      displayName: 'Aggregator',
      supportsWebSearch: false,
      supportsStructuredOutput: true,
      supportsTemperature: true,
      inputPricePerMtok: 3,
      outputPricePerMtok: 15,
      active: true,
      version: 0,
    },
  ] satisfies Schemas['ModelResponse'][],
  recipient: {
    id: 21,
    email: 'leser@example.test',
    displayName: 'Leser',
    active: true,
    version: 0,
  } satisfies Schemas['RecipientResponse'],
  run: {
    id: 7,
    topicId: 1,
    topicName: 'KI-News',
    status: 'COMPLETED',
    periodFrom: '2026-11-23',
    periodTo: '2026-11-30',
    startedAt: '2026-11-30T06:00:00Z',
    finishedAt: '2026-11-30T06:01:30Z',
    pdfAvailable: true,
  } satisfies Schemas['RunResponse'],
  budget: {
    monthlyLimitUsd: 10,
    warnPercent: 80,
    currency: 'USD',
    source: 'database',
    month: '2026-12-01',
    spentUsd: 8.5,
    spentPercent: 85,
    warningReached: true,
    exhausted: false,
  } satisfies Schemas['BudgetResponse'],
}

export function page<T>(content: T[]) {
  return { content, page: { size: 200, number: 0, totalElements: content.length, totalPages: 1 } }
}

/** Default answers of the API; tests override single endpoints with server.use(...). */
export const handlers = [
  http.get('*/api/v1/topics', () => HttpResponse.json(page([fixtures.topic]))),
  http.get('*/api/v1/topics/:id', () => HttpResponse.json(fixtures.topic)),
  http.get('*/api/v1/topics/:id/models', () => HttpResponse.json({ modelIds: [10] })),
  http.get('*/api/v1/topics/:id/recipients', () => HttpResponse.json({ recipientIds: [21] })),
  http.get('*/api/v1/schedules', () => HttpResponse.json(page([fixtures.schedule]))),
  http.get('*/api/v1/schedules/preview', () =>
    HttpResponse.json({ nextRuns: ['2026-12-07T06:00:00Z', '2026-12-14T06:00:00Z'] }),
  ),
  http.get('*/api/v1/models', () => HttpResponse.json(page(fixtures.models))),
  http.get('*/api/v1/providers', () =>
    HttpResponse.json(
      page([
        {
          id: 1,
          code: 'ANTHROPIC',
          displayName: 'Anthropic',
          secretName: 'test/secret',
          secretPresent: true,
          active: true,
          version: 0,
        },
      ]),
    ),
  ),
  http.get('*/api/v1/recipients', () => HttpResponse.json(page([fixtures.recipient]))),
  http.get('*/api/v1/runs', () =>
    HttpResponse.json({ ...page([fixtures.run]), page: { size: 20, number: 0, totalElements: 1, totalPages: 1 } }),
  ),
  http.get('*/api/v1/budget', () => HttpResponse.json(fixtures.budget)),
  http.get('*/api/v1/costs', () =>
    HttpResponse.json({
      from: '2026-12-01',
      to: '2026-12-01',
      groupBy: 'topic',
      currency: 'USD',
      totalUsd: 0,
      rows: [],
    }),
  ),
]

export const server = setupServer(...handlers)
