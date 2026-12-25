import type { CategoryChange, Transaction } from './types'

/** What the message after changing a category says about other transactions. */
export function categoryChangeMessage({ alsoChanged, ruleLearned }: Pick<CategoryChange, 'alsoChanged' | 'ruleLearned'>): string {
  if (!ruleLearned) return 'Only this transaction changes.'
  const next = 'New ones like it will be sorted the same way.'
  if (alsoChanged === 0) return next
  return `${alsoChanged} similar transaction${alsoChanged === 1 ? '' : 's'} changed too. ${next}`
}

/** Sum per currency, euros first: amounts in different currencies are never added together. */
export function totalsByCurrency(transactions: Pick<Transaction, 'amount' | 'currency'>[]): [string, number][] {
  const totals = new Map<string, number>()
  for (const t of transactions) totals.set(t.currency, (totals.get(t.currency) ?? 0) + t.amount)
  return [...totals].sort(([a], [b]) => Number(b === 'EUR') - Number(a === 'EUR') || a.localeCompare(b))
}
