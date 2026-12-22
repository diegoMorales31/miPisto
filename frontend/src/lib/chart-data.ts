import type { CategoryTotal, MonthTotals } from './types'
import { formatMonthShort } from './format'

export interface CategoryColumn extends CategoryTotal {
  /** The categories added up in this column; only the "Rest" column has them. */
  folded?: CategoryTotal[]
}

/**
 * One column per category, largest first. When there are more than maxColumns, the smallest are added up in
 * a last one called "Rest" (not "Other", which is a category of its own).
 */
export function categoryColumns(categories: CategoryTotal[], maxColumns = 5): CategoryColumn[] {
  const sorted = [...categories].sort((a, b) => b.amount - a.amount)
  if (sorted.length <= maxColumns) return sorted
  const folded = sorted.slice(maxColumns - 1)
  const amount = folded.reduce((sum, c) => sum + c.amount, 0)
  return [...sorted.slice(0, maxColumns - 1), { categoryId: null, name: 'Rest', color: '#9E9E9E', amount, folded }]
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
