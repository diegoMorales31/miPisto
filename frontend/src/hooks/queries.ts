import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api } from '@/lib/api'
import type {
  BalanceSummary,
  Bank,
  BankOverview,
  Category,
  MonthSummary,
  MonthTransactions,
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

export function useSync() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: () => api.post<{ imported: number }>('/api/sync'),
    onSuccess: ({ imported }) => {
      toast.success(imported === 0 ? 'You are up to date' : `${imported} new transaction${imported === 1 ? '' : 's'}`)
      client.invalidateQueries()
    },
    onError: (e: Error) => toast.error('Sync failed', { description: e.message }),
  })
}
