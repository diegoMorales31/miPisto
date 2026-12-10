import { describe, expect, it } from 'vitest'
import { addMonths, currentMonth, parseMonth } from './month'

describe('month helpers', () => {
  it('moves across year boundaries', () => {
    expect(addMonths('2026-01', -1)).toBe('2025-12')
    expect(addMonths('2026-12', 1)).toBe('2027-01')
    expect(addMonths('2026-06', -5)).toBe('2026-01')
  })
  it('falls back to the current month for missing or malformed values', () => {
    const today = new Date(2026, 11, 10)
    expect(currentMonth(today)).toBe('2026-12')
    expect(parseMonth(null, today)).toBe('2026-12')
    expect(parseMonth('2026-13', today)).toBe('2026-12')
    expect(parseMonth('november', today)).toBe('2026-12')
    expect(parseMonth('2026-03', today)).toBe('2026-03')
  })
})
