import { formatMoney } from './format'
import type { Plan, PlanFunds } from './types'

/** "2027-06-15" → "15 Jun 2027" */
export function formatDueDate(iso: string): string {
  const [y, m, d] = iso.split('-').map(Number)
  return new Date(y, m - 1, d).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })
}

/**
 * Reads an amount typed the Spanish way or the English way: "1.234,56", "1234,56", "1234.56", "1 234".
 * Returns null for anything that is not a plain amount with at most 2 decimals.
 */
export function parseAmount(text: string): number | null {
  let s = text.trim().replace(/\s|€/g, '')
  if (!s) return null
  if (s.includes(',')) s = s.replace(/\./g, '').replace(',', '.')
  else if (/^\d{1,3}(\.\d{3})+$/.test(s)) s = s.replace(/\./g, '') // "1.234" = one thousand two hundred…
  if (!/^\d+(\.\d{1,2})?$/.test(s)) return null
  return Number(s)
}

const plural = (n: number, word: string) => `${n} ${word}${n === 1 ? '' : 's'}`

/** The one line under the bar that says where the plan stands. */
export function planStatusLine(plan: Plan): string {
  if (plan.status === 'REACHED') return 'Goal reached'
  const left = `${formatMoney(plan.remaining)} left`
  if (plan.status === 'OVERDUE') return `Overdue by ${plural(-(plan.daysLeft ?? 0), 'day')} · ${left}`
  if (plan.dueDate === null || plan.monthlyNeeded === null) return left
  if (plan.daysLeft === 0) return `${left} · due today`
  return `${left} · about ${formatMoney(plan.monthlyNeeded)}/month to make it by ${formatDueDate(plan.dueDate)}`
}

/** Days until the due date, in words: "in 3 days", "tomorrow", "today", "12 days ago". */
export function dueIn(daysLeft: number): string {
  if (daysLeft === 0) return 'today'
  if (daysLeft === 1) return 'tomorrow'
  if (daysLeft > 0) return `in ${plural(daysLeft, 'day')}`
  return `${plural(-daysLeft, 'day')} ago`
}

/**
 * How much more can be set apart: what is free in the account, never below zero.
 * null when the balance is unknown (no bank connected), which means there is no limit to check.
 */
export function freeToSetApart(funds: PlanFunds | undefined): number | null {
  if (!funds || funds.free === null) return null
  return Math.max(0, funds.free)
}

/** The same sentence the server sends when a plan would go over the balance. */
export function overBalanceMessage(funds: PlanFunds): string {
  return `You can set apart at most ${formatMoney(Math.max(0, funds.free ?? 0))} more: your balance is ${formatMoney(funds.balance ?? 0)} and ${formatMoney(funds.setApart)} is already set apart in your plans.`
}
