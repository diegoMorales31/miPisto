import { describe, expect, it } from 'vitest'
import { dueIn, formatDueDate, freeToSetApart, overBalanceMessage, parseAmount, planStatusLine } from './plans'
import type { Plan } from './types'

const plain = (s: string) => s.replace(/[  ]/g, ' ')
const plan = (p: Partial<Plan>): Plan => ({
  id: 1, name: 'Japan', targetAmount: 5000, savedAmount: 3200, dueDate: '2027-06-15', progress: 64,
  remaining: 1800, daysLeft: 187, monthlyNeeded: 257.15, status: 'ACTIVE', version: 0, ...p,
})

describe('parseAmount', () => {
  it('reads Spanish and English ways of writing money', () => {
    expect(parseAmount('1.234,56')).toBe(1234.56)
    expect(parseAmount('1234,5')).toBe(1234.5)
    expect(parseAmount('1234.56')).toBe(1234.56)
    expect(parseAmount('1.234')).toBe(1234)
    expect(parseAmount(' 300 € ')).toBe(300)
  })
  it('rejects what is not a plain amount', () => {
    expect(parseAmount('')).toBeNull()
    expect(parseAmount('abc')).toBeNull()
    expect(parseAmount('-5')).toBeNull()
    expect(parseAmount('10,555')).toBeNull()
  })
})

describe('planStatusLine', () => {
  it('active with a due date: what is left and what to set apart per month', () => {
    expect(plain(planStatusLine(plan({})))).toBe('1.800,00 € left · about 257,15 €/month to make it by 15 Jun 2027')
  })
  it('overdue, reached, undated and due today', () => {
    expect(plain(planStatusLine(plan({ status: 'OVERDUE', daysLeft: -12, monthlyNeeded: null })))).toBe('Overdue by 12 days · 1.800,00 € left')
    expect(planStatusLine(plan({ status: 'REACHED', remaining: 0 }))).toBe('Goal reached')
    expect(plain(planStatusLine(plan({ dueDate: null, daysLeft: null, monthlyNeeded: null })))).toBe('1.800,00 € left')
    expect(plain(planStatusLine(plan({ daysLeft: 0, monthlyNeeded: 1800 })))).toBe('1.800,00 € left · due today')
  })
})

describe('dates', () => {
  it('formats due dates and days left', () => {
    expect(formatDueDate('2027-06-15')).toBe('15 Jun 2027')
    expect(dueIn(0)).toBe('today')
    expect(dueIn(1)).toBe('tomorrow')
    expect(dueIn(30)).toBe('in 30 days')
    expect(dueIn(-1)).toBe('1 day ago')
  })
})

describe('freeToSetApart', () => {
  it('is what is free in the account, never negative, and null without a balance', () => {
    expect(freeToSetApart({ balance: 3240.57, setApart: 2000, free: 1240.57 })).toBe(1240.57)
    expect(freeToSetApart({ balance: 100, setApart: 500, free: -400 })).toBe(0)
    expect(freeToSetApart({ balance: null, setApart: 300, free: null })).toBeNull()
    expect(freeToSetApart(undefined)).toBeNull()
  })
  it('explains the limit like the server does', () => {
    expect(plain(overBalanceMessage({ balance: 3240.57, setApart: 2000, free: 1240.57 }))).toBe(
      'You can set apart at most 1.240,57 € more: your balance is 3.240,57 € and 2.000,00 € is already set apart in your plans.')
  })
})
