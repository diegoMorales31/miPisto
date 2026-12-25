import { describe, expect, it } from 'vitest'
import { categoryColumns, percentages, trendSeries } from './chart-data'
import type { CategoryTotal } from './types'

const cat = (name: string, amount: number): CategoryTotal => ({ categoryId: name.length, name, color: '#000', amount })

describe('categoryColumns', () => {
  it('keeps every category when there are few', () => {
    expect(categoryColumns([cat('Food', 10), cat('Groceries', 30)]).map((c) => c.name)).toEqual(['Groceries', 'Food'])
  })
  it('adds up the smallest in Rest and says which they are', () => {
    const columns = categoryColumns([cat('Health', 73), cat('Transport', 63), cat('Shopping', 9), cat('Groceries', 5)], 3)
    expect(columns.map((c) => c.name)).toEqual(['Health', 'Transport', 'Rest'])
    expect(columns[2].amount).toBe(14)
    expect(columns[2].folded?.map((c) => c.name)).toEqual(['Shopping', 'Groceries'])
  })
  it('treats the Other category like any other, never mixed up with Rest', () => {
    const columns = categoryColumns([cat('Other', 50), cat('A', 40), cat('B', 2), cat('C', 1)], 3)
    expect(columns.map((c) => [c.name, c.amount])).toEqual([['Other', 50], ['A', 40], ['Rest', 3]])
  })
})

describe('percentages and trend', () => {
  it('handles an empty month without dividing by zero', () => {
    expect(percentages([0, 0])).toEqual([0, 0])
    expect(percentages([75, 25])).toEqual([75, 25])
    expect(percentages([75, 25, -40])).toEqual([75, 25, 0])
  })
  it('labels months and splits the series', () => {
    const s = trendSeries([{ month: '2026-10', spent: 40, income: 0 }, { month: '2026-11', spent: 100, income: 1000 }])
    expect(s).toEqual({ labels: ['Oct', 'Nov'], spent: [40, 100], income: [0, 1000] })
  })
})
