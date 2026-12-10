import type { YearMonth } from './types'

const moneyFormatters = new Map<string, Intl.NumberFormat>()

/** 1234.5 → "1.234,50 €" (Spanish grouping, as the bank shows it). */
export function formatMoney(amount: number, currency = 'EUR'): string {
  let formatter = moneyFormatters.get(currency)
  if (!formatter) {
    formatter = new Intl.NumberFormat('es-ES', {
      style: 'currency',
      currency,
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
      useGrouping: 'always',
    })
    moneyFormatters.set(currency, formatter)
  }
  return formatter.format(amount)
}

/** Like formatMoney, with an explicit + for money in: "+1.200,00 €", "−64,35 €". */
export function formatSignedMoney(amount: number, currency = 'EUR'): string {
  const text = formatMoney(Math.abs(amount), currency)
  if (amount > 0) return `+${text}`
  if (amount < 0) return `−${text}`
  return text
}

/** "2026-11-03" → "3 Nov" */
export function formatDay(isoDate: string): string {
  const [y, m, d] = isoDate.split('-').map(Number)
  return new Date(y, m - 1, d).toLocaleDateString('en-GB', { day: 'numeric', month: 'short' })
}

/** "2026-11" → "November 2026" */
export function formatMonth(month: YearMonth): string {
  const [y, m] = month.split('-').map(Number)
  return new Date(y, m - 1, 1).toLocaleDateString('en-GB', { month: 'long', year: 'numeric' })
}

/** "2026-11" → "Nov" */
export function formatMonthShort(month: YearMonth): string {
  const [y, m] = month.split('-').map(Number)
  return new Date(y, m - 1, 1).toLocaleDateString('en-GB', { month: 'short' })
}

/** ISO instant → "10 Dec, 12:27" in local time. */
export function formatDateTime(iso: string): string {
  return new Date(iso).toLocaleString('en-GB', {
    day: 'numeric',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  })
}

/**
 * Money split for display with dimmed cents, as in the mockups ("30.890" + ",60 €").
 * Everything from the decimal separator on goes into `rest`, so the currency stays with it.
 */
export function splitMoney(amount: number, currency = 'EUR'): { main: string; rest: string } {
  const text = formatMoney(amount, currency)
  const decimal = text.lastIndexOf(',')
  return decimal < 0 ? { main: text, rest: '' } : { main: text.slice(0, decimal), rest: text.slice(decimal) }
}
