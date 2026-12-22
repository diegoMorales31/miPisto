import { useMutation, useQuery, useQueryClient, type QueryClient } from '@tanstack/react-query'
import { MinusCircleIcon } from 'lucide-react'
import { createElement } from 'react'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'
import { api } from '@/lib/api'
import { categoryChangeMessage } from '@/lib/categories'
import type {
  BalanceSummary,
  Bank,
  BankConnection,
  BankOverview,
  Budget,
  Category,
  CategoryChange,
  CategoryRule,
  FixedExpense,
  FixedExpenseInput,
  MonthSummary,
  MonthTransactions,
  Plan,
  PlanFunds,
  PlanInput,
  SyncResult,
  YearMonth,
} from '@/lib/types'

export const useTransactions = (month: YearMonth) =>
  useQuery({
    queryKey: ['transactions', month],
    queryFn: () => api.get<MonthTransactions>(`/api/transactions?month=${month}`),
  })

export const useSummary = (month: YearMonth) =>
  useQuery({
    queryKey: ['summary', month],
    queryFn: () => api.get<MonthSummary>(`/api/summary?month=${month}`),
  })

export const useBalance = () =>
  useQuery({ queryKey: ['balance'], queryFn: () => api.get<BalanceSummary>('/api/balance') })

export const useCategories = () =>
  useQuery({
    queryKey: ['categories'],
    queryFn: () => api.get<Category[]>('/api/categories'),
    staleTime: Infinity,
  })

export const useBankOverview = () =>
  useQuery({ queryKey: ['bank'], queryFn: () => api.get<BankOverview>('/api/bank/connections') })

export const useBanks = (enabled: boolean) =>
  useQuery({
    queryKey: ['banks'],
    queryFn: () => api.get<Bank[]>('/api/bank/banks'),
    enabled,
    staleTime: 60 * 60 * 1000,
  })

export const useMe = () =>
  useQuery({
    queryKey: ['me'],
    queryFn: () => api.get<{ username: string }>('/api/me'),
    staleTime: Infinity,
  })

export function useSignOutOtherDevices() {
  return useMutation({
    mutationFn: () => api.post<void>('/api/account/sign-out-others'),
    onSuccess: () => toast.success('Your other devices are signed out'),
    onError: (e: Error) => toast.error('Could not sign out the other devices', { description: e.message }),
  })
}

/** Everything that depends on how transactions are sorted, in every month. */
function refreshCategories(client: QueryClient) {
  for (const key of ['transactions', 'summary', 'budget', 'rules']) client.invalidateQueries({ queryKey: [key] })
}

export const useRules = () =>
  useQuery({ queryKey: ['rules'], queryFn: () => api.get<CategoryRule[]>('/api/rules') })

export function useDeleteRule() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (rule: CategoryRule) => api.delete(`/api/rules/${rule.id}`),
    onSuccess: () => {
      toast.success('Rule deleted')
      refreshCategories(client)
    },
    onError: (e: Error) => toast.error('Could not delete the rule', { description: e.message }),
  })
}

/** Changing one category also applies to similar transactions; the message says how many and offers Undo. */
export function useUpdateCategory() {
  const client = useQueryClient()
  const undo = useMutation({
    mutationFn: (undoId: string) => api.post<void>(`/api/transactions/category-changes/${undoId}/undo`),
    onSuccess: () => {
      toast.success('Change undone')
      refreshCategories(client)
    },
    onError: (e: Error) => toast.error('Could not undo the change', { description: e.message }),
  })
  return useMutation({
    mutationFn: ({ id, categoryId }: { id: number; categoryId: number }) =>
      api.put<CategoryChange>(`/api/transactions/${id}/category`, { categoryId }),
    onSuccess: (change) => {
      toast.success(`Moved to ${change.transaction.categoryName}`, {
        description: categoryChangeMessage(change),
        duration: 10_000,
        action: { label: 'Undo', onClick: () => undo.mutate(change.undoId) },
      })
      refreshCategories(client)
    },
    onError: (e: Error) => toast.error('Could not change the category', { description: e.message }),
  })
}

/** Shared by the Sync button and the sync on opening, so the button shows when either is running. */
export const SYNC_KEY = ['sync']

const newTransactions = (n: number) => `${n} new transaction${n === 1 ? '' : 's'}`

/**
 * Sync with the bank. "You are up to date" only when every bank answered; otherwise a red message says
 * what failed (e.g. expired access) and offers to reconnect.
 */
export function useSync() {
  const client = useQueryClient()
  const navigate = useNavigate()
  return useMutation({
    mutationKey: SYNC_KEY,
    mutationFn: () => api.post<SyncResult>('/api/sync'),
    onSuccess: ({ imported, problems }) => {
      client.invalidateQueries()
      if (problems.length > 0) {
        const needsReconnect = problems.some((p) => p.includes('Reconnect'))
        toast.error(imported > 0 ? `${newTransactions(imported)}, but not everything could be updated` : 'Not everything could be updated', {
          description: problems.join(' '),
          duration: 10_000,
          action: needsReconnect ? { label: 'Reconnect', onClick: () => navigate('/bank') } : undefined,
        })
        return
      }
      toast.success(imported === 0 ? 'You are up to date' : newTransactions(imported))
    },
    onError: (e: Error) => toast.error('Sync failed', { description: e.message }),
  })
}

/**
 * Stops reading a bank. Its balance leaves the totals and the money free for plans, so those refresh too;
 * transactions already imported stay.
 */
export function useDisconnectBank() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (connection: BankConnection) => api.delete(`/api/bank/connections/${connection.id}`),
    onSuccess: (_, connection) => {
      toast.success(`${connection.bankName} disconnected`, {
        description: 'Transactions already imported stay in MiPisto.',
      })
      client.invalidateQueries({ queryKey: ['bank'] })
      client.invalidateQueries({ queryKey: ['balance'] })
      client.invalidateQueries({ queryKey: ['plans'] })
    },
    onError: (e: Error) => toast.error('Could not disconnect the bank', { description: e.message }),
  })
}

/**
 * The quiet sync when the app opens: no message when nothing changed, a short one for new transactions,
 * and an error only when the bank access has ended (other problems go to the console, so opening the app
 * never nags). The Sync button still reports everything.
 */
export function useAutoSync() {
  const client = useQueryClient()
  const navigate = useNavigate()
  return useMutation({
    mutationKey: SYNC_KEY,
    mutationFn: () => api.post<SyncResult>('/api/sync?reason=open'),
    onSuccess: ({ imported, problems, skipped }) => {
      if (skipped) return
      client.invalidateQueries()
      if (imported > 0) toast.success(newTransactions(imported))
      const reconnect = problems.filter((p) => p.includes('Reconnect'))
      if (reconnect.length > 0) {
        toast.error('Your bank access has ended', {
          description: reconnect.join(' '),
          duration: 10_000,
          action: { label: 'Reconnect', onClick: () => navigate('/bank') },
        })
      } else if (problems.some((p) => p.includes('may be missing'))) {
        // Said only once by the server, so it must not end up only in the console.
        toast.warning('Some transactions may be missing', { description: problems.join(' '), duration: 10_000 })
      } else if (problems.length > 0) {
        console.warn('Sync on opening:', problems.join(' '))
      }
    },
    onError: (e: Error) => console.warn('Sync on opening failed:', e.message),
  })
}

/** Balance vs money set apart. Keyed under 'plans', so every plan change refreshes it too. */
export const usePlanFunds = () =>
  useQuery({ queryKey: ['plans', 'funds'], queryFn: () => api.get<PlanFunds>('/api/plans/funds') })

export const usePlans = () =>
  useQuery({ queryKey: ['plans', 'list'], queryFn: () => api.get<Plan[]>('/api/plans') })

/** Creates a plan, or updates it when an id is given. */
export function useSavePlan() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ id, input }: { id?: number; input: PlanInput }) =>
      id === undefined ? api.post<Plan>('/api/plans', input) : api.put<Plan>(`/api/plans/${id}`, input),
    onSuccess: (plan, { id }) => {
      toast.success(id === undefined ? `Plan "${plan.name}" created` : 'Plan saved')
      client.invalidateQueries({ queryKey: ['plans'] })
    },
    // Refused because it changed elsewhere: get the latest, for when the form is opened again.
    onError: () => client.invalidateQueries({ queryKey: ['plans'] }),
  })
}

export function useAddMoney() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ id, amount }: { id: number; amount: number }) => api.post<Plan>(`/api/plans/${id}/money`, { amount }),
    onSuccess: (plan, { amount }) => {
      const description = `${plan.name}: ${plan.progress}% saved.`
      if (amount < 0) {
        // Red like an error (sonner's richColors), but with a minus icon: money left the plan, nothing failed.
        toast.error('Money taken out', { description, icon: createElement(MinusCircleIcon, { className: 'size-4' }) })
      } else {
        toast.success(plan.status === 'REACHED' ? `Goal reached for "${plan.name}"` : 'Money set apart', { description })
      }
      client.invalidateQueries({ queryKey: ['plans'] })
    },
  })
}

export function useDeletePlan() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (plan: Plan) => api.delete(`/api/plans/${plan.id}`),
    onSuccess: (_, plan) => {
      toast.success(`Plan "${plan.name}" deleted`)
      client.invalidateQueries({ queryKey: ['plans'] })
    },
    onError: (e: Error) => toast.error('Could not delete the plan', { description: e.message }),
  })
}

/** "My budget" against a month. Every budget change refreshes all months, since the budget is the same each month. */
export const useBudget = (month: YearMonth) =>
  useQuery({ queryKey: ['budget', month], queryFn: () => api.get<Budget>(`/api/budget?month=${month}`) })

/** null clears the expected income. */
export function useSetExpectedIncome() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (amount: number | null) => api.put<void>('/api/budget/income', { amount }),
    onSuccess: () => client.invalidateQueries({ queryKey: ['budget'] }),
  })
}

/** null removes the category's limit. */
export function useSetCategoryLimit() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ categoryId, amount }: { categoryId: number; amount: number | null }) =>
      api.put<void>(`/api/budget/categories/${categoryId}`, { amount }),
    onSuccess: () => client.invalidateQueries({ queryKey: ['budget'] }),
  })
}

/** Creates a fixed expense, or updates it when an id is given. */
export function useSaveFixedExpense() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ id, input }: { id?: number; input: FixedExpenseInput }) =>
      id === undefined
        ? api.post<FixedExpense>('/api/budget/fixed-expenses', input)
        : api.put<FixedExpense>(`/api/budget/fixed-expenses/${id}`, input),
    onSuccess: () => client.invalidateQueries({ queryKey: ['budget'] }),
  })
}

export function useDeleteFixedExpense() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (expense: FixedExpense) => api.delete(`/api/budget/fixed-expenses/${expense.id}`),
    onSuccess: (_, expense) => {
      toast.success(`"${expense.name}" removed from your fixed expenses`)
      client.invalidateQueries({ queryKey: ['budget'] })
    },
    onError: (e: Error) => toast.error('Could not remove the fixed expense', { description: e.message }),
  })
}
