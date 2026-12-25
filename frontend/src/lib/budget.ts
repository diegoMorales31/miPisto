import { formatMoney } from './format'
import type { Budget, CategoryBudget, FixedExpense } from './types'

/** An amount as the user would type it back into an input: 1234.5 → "1234,5", null/0 → "". */
export function amountText(amount: number | null): string {
  return amount === null || amount === 0 ? '' : String(amount).replace('.', ',')
}

/** A suggestion rounded to a friendly figure: up to the next 5 €, or 10 € above 100 €. */
export function roundSuggestion(amount: number): number {
  if (amount <= 0) return 0
  const step = amount > 100 ? 10 : 5
  return Math.ceil(amount / step) * step
}

/** The question the assistant asks for one category, mentioning its fixed expenses when it has any. */
export function categoryQuestion(category: CategoryBudget, fixedExpenses: FixedExpense[]): string {
  const fixed = fixedExpenses.filter((e) => e.categoryId === category.categoryId)
  if (fixed.length === 0) return `How much do you expect to spend on ${category.name} each month?`
  const names = fixed.map((e) => e.name).join(', ')
  return `Besides your fixed ${formatMoney(category.fixed)} (${names}), how much more do you expect to spend on ${category.name} each month?`
}

/** The hint under a question: what the last three months looked like. */
export function averageHint(average: number, what = 'spent'): string {
  if (average <= 0) return `Nothing ${what} in the last 3 months.`
  return `You ${what} about ${formatMoney(average)} a month over the last 3 months.`
}

/** The one line under a category's bar. */
export function categoryLine(c: CategoryBudget): string {
  if (c.planned === null) return c.spent > 0 ? `${formatMoney(c.spent)} spent · no limit set` : 'No limit set'
  if (c.status === 'OVER') return `${formatMoney(c.spent - c.planned)} over · ${formatMoney(c.spent)} of ${formatMoney(c.planned)}`
  return `${formatMoney(c.planned - c.spent)} left · ${formatMoney(c.spent)} of ${formatMoney(c.planned)}`
}

/** The headline of the summary: what is left after the plan, or what is missing to set it up. */
export function unassignedLine(budget: Pick<Budget, 'unassigned' | 'planned'>): string {
  if (budget.unassigned === null) return 'Add your expected income to see what is left after your budget.'
  if (budget.unassigned < 0) return `Your budget plans ${formatMoney(-budget.unassigned)} more than you expect to earn.`
  if (budget.planned === 0) return `${formatMoney(budget.unassigned)} a month, nothing planned yet.`
  return `${formatMoney(budget.unassigned)} a month left unassigned after your budget.`
}

/** True once the user has answered anything, so the page shows the budget instead of the start screen. */
export function hasBudget(budget: Budget): boolean {
  return budget.expectedIncome !== null || budget.fixedExpenses.length > 0 || budget.categories.some((c) => c.limit !== null)
}

/** "1" → 1, "" → null; anything that is not a whole day 1–31 is undefined (invalid). */
export function parseDay(text: string): number | null | undefined {
  const s = text.trim()
  if (!s) return null
  if (!/^\d{1,2}$/.test(s)) return undefined
  const day = Number(s)
  return day >= 1 && day <= 31 ? day : undefined
}

/** "on the 1st", "on the 22nd" */
export function dayLabel(day: number): string {
  const suffix = day % 10 === 1 && day !== 11 ? 'st' : day % 10 === 2 && day !== 12 ? 'nd' : day % 10 === 3 && day !== 13 ? 'rd' : 'th'
  return `on the ${day}${suffix}`
}

/** How a figure is calculated: the formula in words, the same with the real numbers, and an optional note. */
export interface Equation {
  formula: string
  numbers: string | null
  note?: string
}

const sumOf = (parts: [string, number][], total: number) =>
  `${parts.map(([name, amount]) => `${name} ${formatMoney(amount)}`).join(' + ')} = ${formatMoney(total)}`

/** Share of the plan spent, whole percent; null when nothing is planned. */
export function spentShare(budget: Pick<Budget, 'spent' | 'planned'>): number | null {
  return budget.planned > 0 ? Math.round((budget.spent / budget.planned) * 100) : null
}

export function incomeEquation(budget: Budget): Equation {
  return {
    formula: 'What you told the assistant you expect to earn each month',
    numbers: budget.expectedIncome === null ? 'Not answered yet' : formatMoney(budget.expectedIncome),
    note: `The assistant suggests the average of the 3 months before: total income ÷ 3 = ${formatMoney(budget.suggestedIncome)}.`,
  }
}

export function fixedEquation(budget: Budget): Equation {
  return {
    formula: 'Sum of your fixed expenses',
    numbers: budget.fixedExpenses.length === 0
      ? `No fixed expenses yet = ${formatMoney(0)}`
      : sumOf(budget.fixedExpenses.map((e) => [e.name, e.amount]), budget.fixedTotal),
  }
}

export function limitsEquation(budget: Budget): Equation {
  const limited = budget.categories.filter((c) => c.limit !== null)
  return {
    formula: 'Sum of the limits you set per category',
    numbers: limited.length === 0
      ? `No limits yet = ${formatMoney(0)}`
      : sumOf(limited.map((c) => [c.name, c.limit ?? 0]), budget.limitsTotal),
    note: 'Fixed expenses are not included: each limit is what you expect to spend besides them.',
  }
}

export function unassignedEquation(budget: Budget): Equation {
  const formula = 'Expected income − Fixed expenses − Category limits'
  if (budget.expectedIncome === null || budget.unassigned === null) {
    return { formula, numbers: null, note: 'Add your expected income to calculate it.' }
  }
  return {
    formula,
    numbers: `${formatMoney(budget.expectedIncome)} − ${formatMoney(budget.fixedTotal)} − ${formatMoney(budget.limitsTotal)} = ${formatMoney(budget.unassigned)}`,
  }
}

export function spentEquation(budget: Budget): Equation {
  const share = spentShare(budget)
  return {
    formula: 'Spent ÷ (Fixed expenses + Category limits)',
    numbers: share === null
      ? null
      : `${formatMoney(budget.spent)} ÷ (${formatMoney(budget.fixedTotal)} + ${formatMoney(budget.limitsTotal)}) = ${share}%`,
    note: share === null
      ? 'Nothing is planned yet, so there is nothing to compare with.'
      : 'Spent is the money that went out this month in spending categories, minus refunds; Income and Transfers are left out.',
  }
}

export function categoryEquation(c: CategoryBudget): Equation {
  const formula = `${c.name}: spent ÷ (fixed expenses + limit)`
  if (c.planned === null) {
    return { formula, numbers: null, note: `No fixed expenses or limit, so there is nothing to compare the ${formatMoney(c.spent)} spent with.` }
  }
  const limit = c.limit ?? 0
  if (c.percent === null) {
    return { formula, numbers: `${formatMoney(c.spent)} ÷ (${formatMoney(c.fixed)} + ${formatMoney(limit)})`, note: 'The plan is 0 €, so any spending is over.' }
  }
  return { formula, numbers: `${formatMoney(c.spent)} ÷ (${formatMoney(c.fixed)} + ${formatMoney(limit)}) = ${c.percent}%` }
}
