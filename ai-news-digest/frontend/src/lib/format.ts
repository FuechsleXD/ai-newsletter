import i18n from '@/i18n'

/** Times are shown in Europe/Berlin, as the API counts days there (docs/08-ui-design.md, section 8). */
export const DISPLAY_TIME_ZONE = 'Europe/Berlin'

function locale() {
  return i18n.language === 'en' ? 'en-CA' : 'de-DE'
}

function parts(value: string | Date | undefined | null, withTime: boolean) {
  if (!value) return undefined
  const date = typeof value === 'string' ? new Date(value) : value
  if (Number.isNaN(date.getTime())) return undefined
  return new Intl.DateTimeFormat(locale(), {
    timeZone: DISPLAY_TIME_ZONE,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    ...(withTime ? { hour: '2-digit', minute: '2-digit', hourCycle: 'h23' } : {}),
  }).formatToParts(date)
}

function pick(p: Intl.DateTimeFormatPart[], type: Intl.DateTimeFormatPartTypes) {
  return p.find((part) => part.type === type)?.value ?? ''
}

/** German dd.MM.yyyy HH:mm, English yyyy-MM-dd HH:mm. */
export function formatDateTime(value: string | Date | undefined | null): string {
  const p = parts(value, true)
  if (!p) return '–'
  const date =
    i18n.language === 'en'
      ? `${pick(p, 'year')}-${pick(p, 'month')}-${pick(p, 'day')}`
      : `${pick(p, 'day')}.${pick(p, 'month')}.${pick(p, 'year')}`
  return `${date} ${pick(p, 'hour')}:${pick(p, 'minute')}`
}

/** A date without time; plain dates (yyyy-MM-dd) are not shifted by the time zone. */
export function formatDate(value: string | undefined | null): string {
  if (!value) return '–'
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value)
  if (match) {
    const [, y, m, d] = match
    return i18n.language === 'en' ? `${y}-${m}-${d}` : `${d}.${m}.${y}`
  }
  const p = parts(value, false)
  if (!p) return '–'
  return i18n.language === 'en'
    ? `${pick(p, 'year')}-${pick(p, 'month')}-${pick(p, 'day')}`
    : `${pick(p, 'day')}.${pick(p, 'month')}.${pick(p, 'year')}`
}

/** US dollars, two decimals by default (tables up to four). */
export function formatUsd(value: number | undefined | null, maximumFractionDigits = 2): string {
  if (value === undefined || value === null) return '–'
  return new Intl.NumberFormat(i18n.language === 'en' ? 'en-US' : 'de-DE', {
    style: 'currency',
    currency: 'USD',
    minimumFractionDigits: 2,
    maximumFractionDigits,
  }).format(value)
}

export function formatNumber(value: number | undefined | null): string {
  if (value === undefined || value === null) return '–'
  return new Intl.NumberFormat(i18n.language === 'en' ? 'en-US' : 'de-DE').format(value)
}

export function formatDuration(ms: number | undefined | null): string {
  if (ms === undefined || ms === null) return '–'
  const seconds = Math.round(ms / 1000)
  if (seconds < 60) return `${seconds} s`
  const minutes = Math.floor(seconds / 60)
  return `${minutes} min ${seconds % 60} s`
}

/** Today in Europe/Berlin as yyyy-MM-dd (the API's day boundaries). */
export function todayIso(offsetDays = 0): string {
  const date = new Date(Date.now() + offsetDays * 86_400_000)
  return new Intl.DateTimeFormat('en-CA', { timeZone: DISPLAY_TIME_ZONE }).format(date)
}

export function firstOfMonthIso(): string {
  return `${todayIso().slice(0, 8)}01`
}
