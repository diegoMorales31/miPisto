import type { CategoryTotal, MonthTotals } from './types'
import { formatMonthShort } from './format'

/**
 * Doughnut input: one slice per category, in its own colour, largest first. When there are more than
 * maxSlices, the smallest are folded into "Other", which always comes last (merged with a real "Other").
 */
export function categorySlices(categories: CategoryTotal[], maxSlices = 7): CategoryTotal[] {
  const sorted = [...categories].sort((a, b) => b.amount - a.amount)
  if (sorted.length <= maxSlices) return sorted
  const existingOther = sorted.find((c) => c.name === 'Other')
  const named = sorted.filter((c) => c !== existingOther)
  const kept = named.slice(0, maxSlices - 1)
  const folded = named.slice(maxSlices - 1).reduce((sum, c) => sum + c.amount, 0)
  const other = existingOther ?? { categoryId: null, name: 'Other', color: '#9E9E9E', amount: 0 }
  return [...kept, { ...other, amount: other.amount + folded }]
}

/** Share of the total as a whole percentage; a category with more refunds than spending has no share. */
export function percentages(amounts: number[]): number[] {
  const values = amounts.map((v) => Math.max(v, 0))
  const total = values.reduce((a, b) => a + b, 0)
  return values.map((v) => (total === 0 ? 0 : Math.round((v / total) * 100)))
}

/** Bar chart input: month labels with spent and income series. */
export function trendSeries(trend: MonthTotals[]) {
  return {
    labels: trend.map((t) => formatMonthShort(t.month)),
    spent: trend.map((t) => t.spent),
    income: trend.map((t) => t.income),
  }
}
