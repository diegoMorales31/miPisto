import { describe, expect, it } from 'vitest'
import { categorySlices, percentages, trendSeries } from './chart-data'
import type { CategoryTotal } from './types'

const cat = (name: string, amount: number): CategoryTotal => ({ categoryId: name.length, name, color: '#000', amount })

describe('categorySlices', () => {
  it('keeps every category when there are few', () => {
    expect(categorySlices([cat('Food', 10), cat('Groceries', 30)]).map((c) => c.name)).toEqual(['Groceries', 'Food'])
  })
  it('folds the smallest into Other so the doughnut stays readable', () => {
    const many = [1, 2, 3, 4, 5, 6, 7, 8, 9].map((n) => cat(`C${n}`, n))
    const slices = categorySlices(many, 4)
    expect(slices).toHaveLength(4)
    expect(slices.at(-1)).toMatchObject({ name: 'Other', amount: 1 + 2 + 3 + 4 + 5 + 6 })
    expect(slices.reduce((s, c) => s + c.amount, 0)).toBe(45)
  })
  it('adds the remainder to an existing Other slice, kept last, instead of making a second one', () => {
    const slices = categorySlices([cat('Other', 50), cat('A', 40), cat('B', 2), cat('C', 1)], 2)
    expect(slices.map((c) => c.name)).toEqual(['A', 'Other'])
    expect(slices[1].amount).toBe(53)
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
