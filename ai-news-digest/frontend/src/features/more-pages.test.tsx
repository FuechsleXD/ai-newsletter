import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import { renderApp } from '@/test/render'
import { fixtures, page, server } from '@/test/server'

const runDetail = {
  run: { ...fixtures.run, status: 'RUNNING' as const, finishedAt: undefined },
  currency: 'USD',
  totalCostUsd: 0.1,
  aggregatorModelName: 'Aggregator',
  results: [
    {
      modelId: 10,
      modelName: 'Rechercheur',
      providerCode: 'ANTHROPIC',
      status: 'FAILED',
      errorMessage: 'Zeitüberschreitung',
      costUsd: 0.05,
      costEstimated: true,
    },
  ],
  newsItems: [],
  aggregation: {
    modelName: 'Aggregator',
    inputTokens: 100,
    outputTokens: 50,
    costUsd: 0.05,
    durationMs: 3000,
    costEstimated: false,
  },
  deliveries: [{ recipientId: 21, email: 'leser@example.test', status: 'FAILED', errorMessage: 'Bounce' }],
}

describe('app frame', () => {
  it('shows a not-found page for unknown addresses', async () => {
    renderApp('/gibt-es-nicht')
    expect(await screen.findByText('Seite nicht gefunden')).toBeInTheDocument()
  })

  it('switches between dark and light theme and remembers it', async () => {
    const user = userEvent.setup()
    renderApp('/recipients')
    await user.click(screen.getByRole('button', { name: 'Dunkel' }))
    expect(document.documentElement).toHaveClass('dark')
    expect(window.localStorage.getItem('newsdigest.theme')).toBe('dark')
    await user.click(screen.getByRole('button', { name: 'Hell' }))
    expect(document.documentElement).not.toHaveClass('dark')
    expect(screen.getByRole('button', { name: 'Hell' })).toHaveAttribute('aria-pressed', 'true')
  })

  it('collapses the sidebar to icons', async () => {
    const user = userEvent.setup()
    renderApp('/recipients')
    const nav = screen.getAllByRole('navigation', { name: 'Hauptnavigation' })[0]!
    expect(within(nav).getByText('Topics')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Seitenleiste ein- oder ausklappen' }))
    expect(within(nav).queryByText('Topics')).not.toBeInTheDocument()
    // Collapsed, the links keep their name as tooltip text
    expect(within(nav).getByTitle('Topics')).toHaveAttribute('href', '/topics')
  })

  it('links the engine cockpit for admins in a new tab', async () => {
    renderApp('/recipients')
    const link = await screen.findByRole('link', { name: /Prozesse/ })
    expect(link).toHaveAttribute('href', '/bpm/')
    expect(link).toHaveAttribute('target', '_blank')
  })
})

describe('runs', () => {
  it('cancels a running run after confirmation', async () => {
    let cancelled = false
    server.use(
      http.get('*/api/v1/runs/7', () => HttpResponse.json(runDetail)),
      http.post('*/api/v1/runs/7/cancel', () => {
        cancelled = true
        return HttpResponse.json({ ...fixtures.run, status: 'CANCELLED' })
      }),
    )
    const user = userEvent.setup()
    renderApp('/runs/7')
    expect(await screen.findByText('Läuft')).toBeInTheDocument()
    expect(screen.getByText('Zeitüberschreitung')).toBeInTheDocument()
    expect(screen.getAllByText('geschätzt').length).toBeGreaterThan(0)
    await user.click(screen.getByRole('button', { name: 'Lauf abbrechen' }))
    const dialog = await screen.findByRole('alertdialog')
    await user.click(within(dialog).getByRole('button', { name: 'Lauf abbrechen' }))
    await waitFor(() => expect(cancelled).toBe(true))
    expect(await screen.findByText('Lauf abgebrochen')).toBeInTheDocument()
  })

  it('shows deliveries and the mail preview in a sandboxed frame', async () => {
    server.use(
      http.get('*/api/v1/runs/7', () => HttpResponse.json(runDetail)),
      http.get('*/api/v1/runs/7/mail-preview', () => HttpResponse.html('<p>Digest</p>')),
    )
    const user = userEvent.setup()
    renderApp('/runs/7')
    await user.click(await screen.findByRole('tab', { name: 'Mail' }))
    expect(await screen.findByText('Bounce')).toBeInTheDocument()
    expect(screen.getByText('Fehlgeschlagen')).toBeInTheDocument()
    const frame = await screen.findByTitle('Vorschau der Mail')
    expect(frame).toHaveAttribute('sandbox', '')
    expect(frame).toHaveAttribute('srcdoc', '<p>Digest</p>')
  })

  it('shows the technical facts and the PDF actions', async () => {
    server.use(http.get('*/api/v1/runs/7', () => HttpResponse.json(runDetail)))
    const user = userEvent.setup()
    renderApp('/runs/7')
    await user.click(await screen.findByRole('tab', { name: 'Technik' }))
    expect(await screen.findByText('Lauf-ID')).toBeInTheDocument()
    expect(screen.getByText('100 / 50')).toBeInTheDocument()
    await user.click(screen.getByRole('tab', { name: 'PDF' }))
    expect(await screen.findByRole('button', { name: /PDF öffnen/ })).toBeInTheDocument()
  })

  it('pages through many runs', async () => {
    const pages: string[] = []
    server.use(
      http.get('*/api/v1/runs', ({ request }) => {
        pages.push(new URL(request.url).searchParams.get('page') ?? '')
        return HttpResponse.json({
          content: [fixtures.run],
          page: {
            size: 20,
            number: Number(new URL(request.url).searchParams.get('page')),
            totalElements: 45,
            totalPages: 3,
          },
        })
      }),
    )
    const user = userEvent.setup()
    renderApp('/runs')
    expect(await screen.findByText(/Seite 1 von 3/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /Weiter/ }))
    expect(await screen.findByText(/Seite 2 von 3/)).toBeInTheDocument()
    expect(pages).toContain('1')
  })

  it('shows an empty state when nothing matches', async () => {
    server.use(http.get('*/api/v1/runs', () => HttpResponse.json(page([]))))
    renderApp('/runs?status=FAILED')
    expect(await screen.findByText('Keine Läufe zu diesem Filter')).toBeInTheDocument()
  })
})

describe('costs', () => {
  it('reports costs by model with total and estimated part', async () => {
    const groupings: string[] = []
    server.use(
      http.get('*/api/v1/costs', ({ request }) => {
        const groupBy = new URL(request.url).searchParams.get('groupBy') ?? ''
        groupings.push(groupBy)
        return HttpResponse.json({
          groupBy,
          currency: 'USD',
          totalUsd: 1.5,
          rows: [
            {
              key: 'Rechercheur',
              costUsd: 1,
              estimatedUsd: 0.2,
              runs: 2,
              calls: 4,
              inputTokens: 10,
              outputTokens: 5,
              webSearches: 3,
            },
            { key: 'Aggregator', costUsd: 0.5, estimatedUsd: 0, runs: 2, calls: 2 },
          ],
        })
      }),
    )
    const user = userEvent.setup()
    renderApp('/costs')
    await user.click(await screen.findByRole('tab', { name: 'Modell' }))
    await waitFor(() => expect(groupings).toContain('model'))
    expect(await screen.findByText('Rechercheur')).toBeInTheDocument()
    expect(screen.getByText(/davon 0,20 \$ geschätzt/)).toBeInTheDocument()
    expect(screen.getByText('Summe')).toBeInTheDocument()
  })

  it('saves a new budget', async () => {
    let saved: unknown
    server.use(
      http.put('*/api/v1/budget', async ({ request }) => {
        saved = await request.json()
        return HttpResponse.json({ ...fixtures.budget, monthlyLimitUsd: 25.5 })
      }),
    )
    const user = userEvent.setup()
    renderApp('/costs')
    const limit = await screen.findByLabelText('Budget pro Monat')
    await waitFor(() => expect(limit).toHaveValue('10'))
    await user.clear(limit)
    await user.type(limit, '25,5')
    await user.click(screen.getByRole('button', { name: /Speichern/ }))
    await waitFor(() => expect(saved).toEqual({ monthlyLimitUsd: 25.5, warnPercent: 80 }))
  })
})

describe('models and providers', () => {
  it('creates a model and checks the API rules before sending', async () => {
    let body: Record<string, unknown> | undefined
    server.use(
      http.post('*/api/v1/models', async ({ request }) => {
        body = (await request.json()) as Record<string, unknown>
        return HttpResponse.json({ ...body, id: 99 })
      }),
    )
    const user = userEvent.setup()
    renderApp('/models')
    await user.click(await screen.findByRole('button', { name: /Modell anlegen/ }))
    const dialog = await screen.findByRole('dialog')
    await user.type(within(dialog).getByLabelText('Modell-ID'), 'new-model')
    await user.type(within(dialog).getByLabelText('Anzeigename'), 'Neu')
    const prices = within(dialog).getAllByLabelText(/^(Eingabe|Ausgabe)/)
    await user.type(prices[0]!, '1')
    await user.type(prices[1]!, '2')
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))
    expect(
      await within(dialog).findByText('Modelle mit Websuche brauchen einen Preis pro Websuche.'),
    ).toBeInTheDocument()
    await user.type(within(dialog).getByLabelText(/Pro Websuche/), '0,01')
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))
    await waitFor(() => expect(body).toBeDefined())
    expect(body).toMatchObject({
      providerId: 1,
      modelName: 'new-model',
      displayName: 'Neu',
      supportsWebSearch: true,
      inputPricePerMtok: 1,
      outputPricePerMtok: 2,
      pricePerSearchCall: 0.01,
    })
  })

  it('edits a provider without ever showing a key', async () => {
    let body: Record<string, unknown> | undefined
    server.use(
      http.put('*/api/v1/providers/1', async ({ request }) => {
        body = (await request.json()) as Record<string, unknown>
        return HttpResponse.json({ id: 1, ...body })
      }),
    )
    const user = userEvent.setup()
    renderApp('/models')
    await user.click(await screen.findByRole('button', { name: 'Anthropic bearbeiten' }))
    const dialog = await screen.findByRole('dialog')
    const concurrency = within(dialog).getByLabelText(/Max. parallele Aufrufe/)
    await user.type(concurrency, '3')
    await user.click(within(dialog).getByRole('button', { name: 'Speichern' }))
    await waitFor(() => expect(body).toMatchObject({ secretName: 'test/secret', maxConcurrentCalls: 3, active: true }))
  })

  it('deactivates a model after confirmation', async () => {
    let deactivated = false
    server.use(
      http.post('*/api/v1/models/10/deactivate', () => {
        deactivated = true
        return HttpResponse.json({ ...fixtures.models[0], active: false })
      }),
    )
    const user = userEvent.setup()
    renderApp('/models')
    await user.click(await screen.findByRole('button', { name: 'Rechercheur deaktivieren' }))
    await user.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Deaktivieren' }))
    await waitFor(() => expect(deactivated).toBe(true))
  })
})

describe('recipients and topics', () => {
  it('deactivates a recipient after confirmation', async () => {
    let deactivated = false
    server.use(
      http.post('*/api/v1/recipients/21/deactivate', () => {
        deactivated = true
        return HttpResponse.json({ ...fixtures.recipient, active: false })
      }),
    )
    const user = userEvent.setup()
    renderApp('/recipients')
    await user.click(await screen.findByRole('button', { name: 'leser@example.test deaktivieren' }))
    await user.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Deaktivieren' }))
    await waitFor(() => expect(deactivated).toBe(true))
  })

  it('creates a new topic inactive, assigns models and recipients, then switches it on', async () => {
    const calls: string[] = []
    server.use(
      http.post('*/api/v1/topics', async ({ request }) => {
        const body = (await request.json()) as { active: boolean; name: string }
        calls.push(`create ${body.name} active=${body.active}`)
        return HttpResponse.json({ ...fixtures.topic, id: 5, name: body.name, active: false, version: 0 })
      }),
      http.put('*/api/v1/topics/5/models', () => {
        calls.push('models')
        return HttpResponse.json({ modelIds: [10] })
      }),
      http.put('*/api/v1/topics/5/recipients', () => {
        calls.push('recipients')
        return HttpResponse.json({ recipientIds: [21] })
      }),
      http.get('*/api/v1/topics/5', () => HttpResponse.json({ ...fixtures.topic, id: 5, active: false, version: 2 })),
      http.put('*/api/v1/topics/5', async ({ request }) => {
        const body = (await request.json()) as { active: boolean; version: number }
        calls.push(`activate active=${body.active} v${body.version}`)
        return HttpResponse.json({ ...fixtures.topic, id: 5, active: true, version: 3 })
      }),
    )
    const user = userEvent.setup()
    renderApp('/topics/new')
    await user.type(await screen.findByLabelText('Name'), 'Neues Topic')
    await user.click(await screen.findByRole('checkbox', { name: /Rechercheur/ }))
    await user.click(screen.getByRole('checkbox', { name: /Leser/ }))
    await waitFor(() => expect(screen.getByLabelText(/Aggregator-Modell/)).toHaveValue('11'))
    await user.click(screen.getByRole('button', { name: /Speichern/ }))
    await waitFor(() => expect(calls).toHaveLength(4))
    expect(calls).toEqual(['create Neues Topic active=false', 'models', 'recipients', 'activate active=true v2'])
  })

  it('deactivates a topic after confirmation', async () => {
    let deactivated = false
    server.use(
      http.post('*/api/v1/topics/1/deactivate', () => {
        deactivated = true
        return HttpResponse.json({ ...fixtures.topic, active: false })
      }),
    )
    const user = userEvent.setup()
    renderApp('/topics/1')
    await user.click(await screen.findByRole('button', { name: 'Deaktivieren' }))
    await user.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Deaktivieren' }))
    await waitFor(() => expect(deactivated).toBe(true))
  })

  it('shows an error with retry when a list fails to load', async () => {
    server.use(
      http.get('*/api/v1/recipients', () =>
        HttpResponse.json({ status: 500, title: 'Fehler', traceId: 'trace-1' }, { status: 500 }),
      ),
    )
    renderApp('/recipients')
    expect(await screen.findByText('Auf dem Server ist ein Fehler aufgetreten.')).toBeInTheDocument()
    expect(screen.getByText(/trace-1/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Erneut versuchen/ })).toBeInTheDocument()
  })
})
