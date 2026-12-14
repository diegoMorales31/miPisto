/** Shapes returned by the Spring Boot API (see com.mipisto.dto). Amounts arrive as JSON numbers. */

export type YearMonth = string // "2026-11"

export interface Transaction {
  id: number
  bookingDate: string // "2026-11-03"
  description: string
  merchant: string | null
  amount: number // negative = money out
  currency: string
  categoryId: number | null
  categoryName: string | null
  categoryColor: string | null
  countsAsSpending: boolean
  manuallyCategorized: boolean
  expense: boolean
}

export interface MonthTransactions {
  month: YearMonth
  transactions: Transaction[]
  totalSpent: number
  totalIncome: number
}

export interface CategoryTotal {
  categoryId: number | null
  name: string
  color: string
  amount: number
}

export interface MonthTotals {
  month: YearMonth
  spent: number
  income: number
}

export interface MonthSummary {
  month: YearMonth
  spent: number
  income: number
  net: number
  byCategory: CategoryTotal[]
  trend: MonthTotals[]
}

export interface Category {
  id: number
  name: string
  color: string
  countsAsSpending: boolean
}

export interface AccountBalance {
  name: string | null
  ibanMasked: string | null
  amount: number
  currency: string
}

export interface BalanceSummary {
  totals: Record<string, number>
  accounts: AccountBalance[]
  updatedAt: string | null
  /** The bank ended access for an account: the balance is the last one known. */
  accessExpired: boolean
  empty: boolean
}

export interface BankConnection {
  id: number
  bankName: string
  status: string
  validUntil: string | null
  daysLeft: number | null
  accounts: string[]
  active: boolean
  expiringSoon: boolean
  expired: boolean
}

export interface BankOverview {
  configured: boolean
  connections: BankConnection[]
}

export interface Bank {
  name: string
  country: string
  beta: boolean | null
}

export type PlanStatus = 'ACTIVE' | 'OVERDUE' | 'REACHED'

/** A savings plan ("My plans"). progress is a whole percent, 0–100. */
export interface Plan {
  id: number
  name: string
  targetAmount: number
  savedAmount: number
  dueDate: string | null // "2027-06-15"
  progress: number
  remaining: number
  daysLeft: number | null
  monthlyNeeded: number | null
  status: PlanStatus
}

export interface PlanInput {
  name: string
  targetAmount: number
  savedAmount: number
  dueDate: string | null
}

/** Bank balance (EUR) against the money set apart in plans; balance and free are null without a known balance. */
export interface PlanFunds {
  balance: number | null
  setApart: number
  free: number | null
}

/** Result of a sync: new transactions, and one readable line per bank that failed. */
export interface SyncResult {
  imported: number
  problems: string[]
  /** True when opening the app did not ask the bank because a sync ran moments ago. */
  skipped: boolean
}
