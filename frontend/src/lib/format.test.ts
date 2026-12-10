import { describe, expect, it } from 'vitest'
import { formatDay, formatMoney, formatMonth, formatSignedMoney, splitMoney } from './format'

// Intl may use a narrow no-break space before "€"; compare with plain spaces.
const plain = (s: string) => s.replace(/[  ]/g, ' ')

describe('money', () => {
  it('uses Spanish grouping and two decimals', () => {
    expect(plain(formatMoney(1234.5))).toBe('1.234,50 €')
    expect(plain(formatMoney(0))).toBe('0,00 €')
  })
  it('groups thousands even below 10.000', () => {
    expect(plain(formatMoney(1000))).toBe('1.000,00 €')
  })
  it('marks money in with + and money out with a real minus sign', () => {
    expect(plain(formatSignedMoney(1200))).toBe('+1.200,00 €')
    expect(plain(formatSignedMoney(-64.35))).toBe('−64,35 €')
  })
  it('keeps the account currency', () => {
    expect(plain(formatMoney(10, 'GBP'))).toBe('10,00 GBP')
  })
})

describe('dates', () => {
  it('formats days and months without time-zone drift', () => {
    expect(formatDay('2026-11-03')).toBe('3 Nov')
    expect(formatMonth('2026-11')).toBe('November 2026')
  })
})

describe('splitMoney', () => {
  it('splits the cents and currency off for dimming', () => {
    const s = splitMoney(30890.6)
    expect(plain(s.main)).toBe('30.890')
    expect(plain(s.rest)).toBe(',60 €')
    expect(plain(splitMoney(-64.35).main)).toBe('-64')
  })
})
