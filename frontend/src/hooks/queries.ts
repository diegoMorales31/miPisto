import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { MinusCircleIcon } from 'lucide-react'
import { createElement } from 'react'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'
import { api } from '@/lib/api'
import type {
  BalanceSummary,
  Bank,
  BankConnection,
  BankOverview,
  Category,
  MonthSummary,
  MonthTransactions,
  Plan,
  PlanFunds,
  PlanInput,
  SyncResult,
  Transaction,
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

/** Changing one category also re-applies the learnt rule to other transactions, so refresh every month. */
export function useUpdateCategory() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ id, categoryId }: { id: number; categoryId: number }) =>
      api.put<Transaction>(`/api/transactions/${id}/category`, { categoryId }),
    onSuccess: (t) => {
      toast.success(`Moved to ${t.categoryName}`, {
        description: 'Similar transactions will be sorted the same way from now on.',
      })
      client.invalidateQueries({ queryKey: ['transactions'] })
      client.invalidateQueries({ queryKey: ['summary'] })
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
        toast.error(imported > 0 ? `${newTransactions(imported)}, but not everything could be updated` : 'Your bank could not be updated', {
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
