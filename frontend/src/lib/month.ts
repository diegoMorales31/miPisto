import type { YearMonth } from './types'

const PATTERN = /^\d{4}-(0[1-9]|1[0-2])$/

export function currentMonth(today = new Date()): YearMonth {
  return `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}`
}

export function addMonths(month: YearMonth, delta: number): YearMonth {
  const [y, m] = month.split('-').map(Number)
  const index = y * 12 + (m - 1) + delta
  return `${Math.floor(index / 12)}-${String((index % 12) + 1).padStart(2, '0')}`
}

/** The month from a ?month= value, or the current month when missing or malformed. */
export function parseMonth(value: string | null, today = new Date()): YearMonth {
  return value && PATTERN.test(value) ? value : currentMonth(today)
}
