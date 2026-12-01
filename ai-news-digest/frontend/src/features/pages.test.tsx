import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import { renderApp } from '@/test/render'
import { fixtures, page, server } from '@/test/server'

describe('dashboard', () => {
  it('shows budget, next run and the latest runs', async () => {
    renderApp('/')
    expect(await screen.findByText('8,50 $')).toBeInTheDocument()
    expect(screen.getByText('Warnschwelle von 80 % erreicht.')).toBeInTheDocument()
    expect(await screen.findByText('07.12.2026 07:00')).toBeInTheDocument()
    const recent = await screen.findByRole('link', { name: /KI-News/ })
    expect(recent).toHaveAttribute('href', '/runs/7')
    expect(screen.getByText('Fertig')).toBeInTheDocument()
  })

  it('offers "Jetzt ausführen" only to admins', async () => {
    renderApp('/', ['VIEWER'])
    await screen.findByText('8,50 $')
    expect(screen.queryByRole('button', { name: /Jetzt ausführen/ })).not.toBeInTheDocument()
    expect(screen.queryByText('Prozesse')).not.toBeInTheDocument()
  })

  it('starts a run after confirmation and opens it', async () => {
    let started = 0
    server.use(
      http.post('*/api/v1/topics/1/runs', () => {
        started++
        return HttpResponse.json({ runId: 7, processInstanceId: 'p-1' }, { status: 202 })
      }),
      http.get('*/api/v1/runs/7', () =>
        HttpResponse.json({
          run: fixtures.run,
          results: [],
          newsItems: [],
          deliveries: [],
          currency: 'USD',
          totalCostUsd: 0.5,
        }),
      ),
    )
    const user = userEvent.setup()
    renderApp('/')
    await user.click(await screen.findByRole('button', { name: /Jetzt ausführen/ }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText(/verursacht Kosten/)).toBeInTheDocument()
    await user.click(within(dialog).getByRole('button', { name: /Starten/ }))
    expect(await screen.findByRole('heading', { name: 'KI-News · #7' })).toBeInTheDocument()
    expect(started).toBe(1)
  })

  it('explains a refused run', async () => {
    server.use(
      http.post('*/api/v1/topics/1/runs', () =>
        HttpResponse.json({ status: 422, title: 'Budget erreicht', detail: 'Monatsbudget erreicht' }, { status: 422 }),
      ),
    )
    const user = userEvent.setup()
    renderApp('/')
    await user.click(await screen.findByRole('button', { name: /Jetzt ausführen/ }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: /Starten/ }))
    expect(await screen.findByText('Das Monatsbudget ist ausgeschöpft.')).toBeInTheDocument()
  })
})

describe('topics', () => {
  it('lists topics with estimated cost per run', async () => {
    server.use(
      http.get('*/api/v1/costs', () =>
        HttpResponse.json({ rows: [{ key: 'KI-News', costUsd: 1.5, runs: 3 }], totalUsd: 1.5 }),
      ),
    )
    renderApp('/topics')
    expect(await screen.findByRole('link', { name: 'KI-News' })).toHaveAttribute('href', '/topics/1')
    expect(await screen.findByText('0,50 $')).toBeInTheDocument()
  })

  it('saves topic, models and recipients in the order the API needs', async () => {
    const calls: string[] = []
    server.use(
      http.put('*/api/v1/topics/1', async ({ request }) => {
        const body = (await request.json()) as { name: string; version: number; active: boolean }
        calls.push(`topic ${body.name} v${body.version} active=${body.active}`)
        return HttpResponse.json({ ...fixtures.topic, name: body.name, version: 5 })
      }),
      http.put('*/api/v1/topics/1/models', async ({ request }) => {
        calls.push(`models ${JSON.stringify(await request.json())}`)
        return HttpResponse.json({ modelIds: [10] })
      }),
      http.put('*/api/v1/topics/1/recipients', async ({ request }) => {
        calls.push(`recipients ${JSON.stringify(await request.json())}`)
        return HttpResponse.json({ recipientIds: [21] })
      }),
    )
    const user = userEvent.setup()
    renderApp('/topics/1')
    const name = await screen.findByLabelText('Name')
    await waitFor(() => expect(name).toHaveValue('KI-News'))
    await user.clear(name)
    await user.type(name, 'KI-News neu')
    await user.click(screen.getByRole('button', { name: /Speichern/ }))
    await waitFor(() => expect(calls).toHaveLength(3))
    expect(calls).toEqual([
      'topic KI-News neu v4 active=true',
      'models {"modelIds":[10]}',
      'recipients {"recipientIds":[21]}',
    ])
    expect(await screen.findByText('Gespeichert')).toBeInTheDocument()
  })

  it('needs a research model for an active topic', async () => {
    const user = userEvent.setup()
    renderApp('/topics/1')
    const checkbox = await screen.findByRole('checkbox', { name: /Rechercheur/ })
    await waitFor(() => expect(checkbox).toBeChecked())
    await user.click(checkbox)
    await user.click(screen.getByRole('button', { name: /Speichern/ }))
    expect(await screen.findByText('Ein aktives Topic braucht mindestens ein Recherche-Modell.')).toBeInTheDocument()
  })

  it('offers only fitting models: web search for research, structured output for the aggregator', async () => {
    renderApp('/topics/new')
    expect(await screen.findByRole('checkbox', { name: /Rechercheur/ })).toBeInTheDocument()
    expect(screen.queryByRole('checkbox', { name: /Aggregator/ })).not.toBeInTheDocument()
    const aggregator = screen.getByLabelText(/Aggregator-Modell/)
    expect(within(aggregator).queryByRole('option', { name: /Rechercheur/ })).not.toBeInTheDocument()
    expect(within(aggregator).getByRole('option', { name: /Aggregator/ })).toBeInTheDocument()
  })

  it('is read-only for viewers', async () => {
    renderApp('/topics/1', ['VIEWER'])
    const name = await screen.findByLabelText('Name')
    expect(name).toBeDisabled()
    expect(screen.queryByRole('button', { name: /Speichern/ })).not.toBeInTheDocument()
    expect(screen.getByText(/Du hast Leserechte/)).toBeInTheDocument()
  })

  it('shows a version conflict with the server reason', async () => {
    server.use(
      http.put('*/api/v1/topics/1', () =>
        HttpResponse.json(
          { status: 409, title: 'Konflikt', detail: 'Version veraltet', traceId: 't-9' },
          { status: 409 },
        ),
      ),
    )
    const user = userEvent.setup()
    renderApp('/topics/1')
    await waitFor(async () => expect(await screen.findByLabelText('Name')).toHaveValue('KI-News'))
    await user.click(screen.getByRole('button', { name: /Speichern/ }))
    expect(await screen.findByText('Das geht beim aktuellen Stand nicht.')).toBeInTheDocument()
    expect(screen.getByText(/Version veraltet/)).toBeInTheDocument()
    expect(screen.getByText(/t-9/)).toBeInTheDocument()
  })
})

describe('runs', () => {
  it('filters by status through the address and the API', async () => {
    const queries: string[] = []
    server.use(
      http.get('*/api/v1/runs', ({ request }) => {
        queries.push(new URL(request.url).search)
        return HttpResponse.json(page([fixtures.run]))
      }),
    )
    const user = userEvent.setup()
    renderApp('/runs')
    await screen.findByRole('link', { name: /KI-News/ })
    await user.selectOptions(screen.getByLabelText('Status'), 'FAILED')
    await waitFor(() => expect(queries.at(-1)).toContain('status=FAILED'))
    expect(queries.at(-1)).toContain('page=0')
    expect(queries.at(-1)).toContain('size=20')
  })

  it('shows the detail with results, news items and checks', async () => {
    server.use(
      http.get('*/api/v1/runs/7', () =>
        HttpResponse.json({
          run: fixtures.run,
          currency: 'USD',
          totalCostUsd: 0.4321,
          aggregatorModelName: 'Aggregator',
          results: [
            {
              modelId: 10,
              modelName: 'Rechercheur',
              providerCode: 'ANTHROPIC',
              status: 'SUCCEEDED',
              inputTokens: 1200,
              outputTokens: 300,
              webSearches: 4,
              costUsd: 0.3,
              durationMs: 42000,
            },
          ],
          newsItems: [
            {
              id: 1,
              modelName: 'Rechercheur',
              headline: '<b>Neue Version</b>',
              summary: 'Text',
              url: 'https://example.test/a',
              status: 'VALID',
            },
            { id: 2, modelName: 'Rechercheur', headline: 'Alt', url: 'javascript:alert(1)', status: 'OUT_OF_PERIOD' },
          ],
          deliveries: [],
        }),
      ),
    )
    const user = userEvent.setup()
    renderApp('/runs/7')
    expect(await screen.findByText('0,4321 $')).toBeInTheDocument()
    expect(screen.getByText('Erfolgreich')).toBeInTheDocument()
    await user.click(screen.getByRole('tab', { name: /Meldungen/ }))
    // Text from AI models stays text, and only http(s) links become links (golden rule 3)
    expect(await screen.findByText('<b>Neue Version</b>')).toBeInTheDocument()
    expect(screen.getByText('Außerhalb Zeitraum')).toBeInTheDocument()
    const links = screen.getAllByRole('link', { name: /example\.test/ })
    expect(links).toHaveLength(1)
    expect(links[0]).toHaveAttribute('rel', expect.stringContaining('noreferrer'))
    expect(screen.queryByRole('link', { name: /alert/ })).not.toBeInTheDocument()
  })
})

describe('schedules', () => {
  it('previews the next runs and reports an invalid cron', async () => {
    server.use(
      http.get('*/api/v1/schedules/preview', ({ request }) =>
        new URL(request.url).searchParams.get('cron') === 'kaputt'
          ? HttpResponse.json({ status: 400, detail: 'cron' }, { status: 400 })
          : HttpResponse.json({ nextRuns: ['2026-12-07T06:00:00Z'] }),
      ),
    )
    const user = userEvent.setup()
    renderApp('/schedules')
    await user.click(await screen.findByRole('button', { name: /Zeitplan anlegen/ }))
    const dialog = await screen.findByRole('dialog')
    expect(await within(dialog).findByText('07.12.2026 07:00')).toBeInTheDocument()
    const cron = within(dialog).getByLabelText('Cron-Ausdruck')
    await user.clear(cron)
    await user.type(cron, 'kaputt')
    expect(await within(dialog).findByText('Ungültiger Cron-Ausdruck oder Zeitzone.')).toBeInTheDocument()
  })
})

describe('costs', () => {
  it('validates the budget before saving', async () => {
    const user = userEvent.setup()
    renderApp('/costs')
    const warn = await screen.findByLabelText('Warnung ab')
    await waitFor(() => expect(warn).toHaveValue('80'))
    await user.clear(warn)
    await user.type(warn, '150')
    await user.click(screen.getByRole('button', { name: /Speichern/ }))
    expect(await screen.findByText('Bitte eine ganze Zahl von 1 bis 100 eingeben')).toBeInTheDocument()
  })
})

describe('recipients', () => {
  it('creates a recipient and shows field errors of the API at the field', async () => {
    server.use(
      http.post('*/api/v1/recipients', () =>
        HttpResponse.json(
          {
            status: 400,
            detail: 'Ungültige Anfrage',
            errors: [{ field: 'email', message: 'Mailadresse schon vorhanden' }],
          },
          { status: 400 },
        ),
      ),
    )
    const user = userEvent.setup()
    renderApp('/recipients')
    await user.click(await screen.findByRole('button', { name: /Empfänger anlegen/ }))
    const dialog = await screen.findByRole('dialog')
    await user.type(within(dialog).getByLabelText('Mailadresse'), 'leser@example.test')
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))
    expect(await within(dialog).findByText('Mailadresse schon vorhanden')).toBeInTheDocument()
  })
})

describe('models', () => {
  it('lists providers without keys and models with prices', async () => {
    renderApp('/models')
    expect(await screen.findByText('Anthropic')).toBeInTheDocument()
    expect(screen.getByText('vorhanden')).toBeInTheDocument()
    expect(await screen.findByText('Rechercheur')).toBeInTheDocument()
  })
})

describe('language', () => {
  it('switches to English', async () => {
    const user = userEvent.setup()
    renderApp('/')
    await screen.findByText('8,50 $')
    await user.click(screen.getAllByRole('button', { name: 'English' })[0]!)
    expect(await screen.findByText('Costs this month')).toBeInTheDocument()
    expect(screen.getByText('$8.50')).toBeInTheDocument()
  })
})
