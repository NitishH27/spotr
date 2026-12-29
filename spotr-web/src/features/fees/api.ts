import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { api } from '../../lib/api'
import type { IsoDate } from '../../lib/dates'

export type DueRow = {
  membershipId: string
  memberId: string
  name: string
  phone: string
  planName: string
  startDate: IsoDate
  endDate: IsoDate
  dueMinor: number
  paidMinor: number
  balanceMinor: number
}
export type DuePage = { items: DueRow[]; total: number; page: number; pageSize: number }
export type FeeSummary = { month: string; collectedMinor: number; upiMinor: number; cashMinor: number; dueMinor: number; dueCount: number }
export type PaymentRow = { id: string; memberId: string; name: string; planName: string; amountMinor: number; method: 'UPI' | 'CASH'; paidOn: IsoDate; voided: boolean }

/** Who owes money, oldest first, 50 at a time. */
export function useDues() {
  return useInfiniteQuery({
    queryKey: ['fees', 'dues'],
    queryFn: ({ pageParam }) => api<DuePage>(`/app/fees/dues?page=${pageParam}`),
    initialPageParam: 0,
    getNextPageParam: (last) => ((last.page + 1) * last.pageSize < last.total ? last.page + 1 : undefined),
  })
}

/** One month's collection ("2026-12"; empty = this month) plus everything still due. */
export function useFeeSummary(month = '') {
  return useQuery({ queryKey: ['fees', 'summary', month], queryFn: () => api<FeeSummary>(`/app/fees/summary?month=${month}`) })
}

export function useMonthPayments(month: string) {
  return useQuery({ queryKey: ['fees', 'payments', month], queryFn: () => api<PaymentRow[]>(`/app/fees/payments?month=${month}`) })
}
