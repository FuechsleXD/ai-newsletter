import { readdirSync, readFileSync, statSync } from 'node:fs'
import { join } from 'node:path'
import { describe, expect, it } from 'vitest'
import { ApiError } from '@/api/client'
import { rolesOf } from '@/app/auth'
import i18n from '@/i18n'
import de from '@/i18n/de.json'
import en from '@/i18n/en.json'
import { tokenWithRoles } from '@/test/auth-mock'
import { formatDate, formatDateTime, formatUsd } from './format'
import { problemMessage } from './problem'

function keysOf(tree: object, prefix = ''): string[] {
  return Object.entries(tree).flatMap(([key, value]) =>
    typeof value === 'object' && value !== null ? keysOf(value, `${prefix}${key}.`) : [`${prefix}${key}`],
  )
}

function sourceFiles(dir: string): string[] {
  return readdirSync(dir).flatMap((name: string) => {
    const path = join(dir, name)
    if (statSync(path).isDirectory()) return sourceFiles(path)
    return /\.(ts|tsx)$/.test(name) && !name.endsWith('.test.ts') && !name.endsWith('.test.tsx') ? [path] : []
  })
}

describe('translations', () => {
  it('have the same keys in German and English', () => {
    expect(keysOf(en).sort()).toEqual(keysOf(de).sort())
  })

  it('contain every literal key the code uses', () => {
    const known = new Set(keysOf(de))
    const used = new Set<string>()
    for (const file of sourceFiles(join(import.meta.dirname, '..'))) {
      const text = readFileSync(file, 'utf-8')
      for (const match of text.matchAll(/\bt\(\s*['"]([a-zA-Z0-9_.]+)['"]/g)) used.add(match[1]!)
      for (const match of text.matchAll(/labelKey: '([a-zA-Z0-9_.]+)'/g)) used.add(match[1]!)
    }
    expect([...used].filter((key) => !known.has(key))).toEqual([])
    expect(used.size).toBeGreaterThan(100)
  })
})

describe('format', () => {
  it('shows Berlin time in the format of the language', async () => {
    await i18n.changeLanguage('de')
    expect(formatDateTime('2026-12-07T06:00:00Z')).toBe('07.12.2026 07:00')
    expect(formatDate('2026-12-07')).toBe('07.12.2026')
    // Intl puts a no-break space before the currency sign
    expect(formatUsd(1234.5)).toBe('1.234,50 $')
    await i18n.changeLanguage('en')
    expect(formatDateTime('2026-07-01T22:30:00Z')).toBe('2026-07-02 00:30')
    expect(formatDate('2026-12-07')).toBe('2026-12-07')
    expect(formatUsd(0.12345, 4)).toBe('$0.1235')
  })

  it('shows a dash for missing values', () => {
    expect(formatDateTime(undefined)).toBe('–')
    expect(formatUsd(null)).toBe('–')
  })
})

describe('roles', () => {
  it('reads only the realm roles of the app from the token', () => {
    expect(rolesOf(tokenWithRoles(['VIEWER', 'offline_access']))).toEqual(['VIEWER'])
    expect(rolesOf(tokenWithRoles(['ADMIN', 'VIEWER']))).toEqual(['ADMIN', 'VIEWER'])
  })

  it('treats a broken or missing token as no roles', () => {
    expect(rolesOf('not-a-token')).toEqual([])
    expect(rolesOf(undefined)).toEqual([])
  })
})

describe('problem messages', () => {
  const t = i18n.getFixedT('de')

  it('translate by status and keep the business detail', () => {
    const message = problemMessage(
      new ApiError({ status: 409, detail: 'Zeitplan wird noch verwendet', traceId: 'abc' }),
      t,
    )
    expect(message).toEqual({
      title: 'Das geht beim aktuellen Stand nicht.',
      detail: 'Zeitplan wird noch verwendet',
      traceId: 'abc',
    })
  })

  it('say how long to wait after too many runs', () => {
    expect(problemMessage(new ApiError({ status: 429 }, 600), t).title).toContain('10 min')
  })

  it('hide server details of internal errors', () => {
    expect(problemMessage(new ApiError({ status: 500, detail: 'stack' }), t)).toEqual({
      title: 'Auf dem Server ist ein Fehler aufgetreten.',
      detail: undefined,
      traceId: undefined,
    })
  })

  it('name network failures', () => {
    expect(problemMessage(new TypeError('Failed to fetch'), t).title).toBe('Der Server ist nicht erreichbar.')
  })
})

describe('field errors', () => {
  it('map the API errors to the form fields', () => {
    const error = new ApiError({ status: 400, errors: [{ field: 'name', message: 'schon vergeben' }] })
    expect(error.fieldErrors()).toEqual({ name: 'schon vergeben' })
  })
})
