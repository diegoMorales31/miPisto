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
  /** After refunds; negative when more was refunded than spent. */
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
  /** The figures above are in euros; other currencies are never added to them. */
  otherCurrencies: { currency: string; spent: number; income: number }[]
}

export interface Category {
  id: number
  name: string
  color: string
  /** IGNORED (transfers, Bizum) is neither spending nor income. */
  type: 'SPENDING' | 'INCOME' | 'IGNORED'
}

/** Result of changing a category: how many similar transactions moved too, and the id to undo it all. */
export interface CategoryChange {
  transaction: Transaction
  alsoChanged: number
  ruleLearned: boolean
  undoId: string
}

/** A rule learned from a correction: transactions with this text get this category. */
export interface CategoryRule {
  id: number
  text: string
  categoryName: string
  categoryColor: string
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
  version: number
}

export interface PlanInput {
  name: string
  targetAmount: number
  savedAmount: number
  dueDate: string | null
  /** When editing: the version the form was opened with, so newer data is not overwritten. */
  version?: number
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

/** OK below 80 %, WARNING from 80 % up to the plan, OVER past it; NO_BUDGET without a plan. */
export type BudgetStatus = 'OK' | 'WARNING' | 'OVER' | 'NO_BUDGET'

export interface CategoryBudget {
  categoryId: number
  name: string
  color: string
  /** Expected spending besides fixed expenses; null when not set. */
  limit: number | null
  fixed: number
  /** fixed + limit; null when neither is set. */
  planned: number | null
  spent: number
  averageSpent: number
  percent: number | null
  status: BudgetStatus
}

export interface FixedExpense {
  id: number
  name: string
  amount: number
  categoryId: number | null
  categoryName: string | null
  categoryColor: string | null
  dayOfMonth: number | null
}

export interface FixedExpenseInput {
  name: string
  amount: number
  categoryId: number | null
  dayOfMonth: number | null
}

export interface Budget {
  month: YearMonth
  expectedIncome: number | null
  suggestedIncome: number
  fixedTotal: number
  limitsTotal: number
  planned: number
  /** expectedIncome − planned; null without an expected income. */
  unassigned: number | null
  spent: number
  categories: CategoryBudget[]
  fixedExpenses: FixedExpense[]
}
