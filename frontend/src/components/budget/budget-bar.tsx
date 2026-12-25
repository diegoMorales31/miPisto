import type { BudgetStatus } from '@/lib/types'
import { cn } from '@/lib/utils'

/** Without a budget there is nothing to measure against, so there is no bar. */
type BarStatus = Exclude<BudgetStatus, 'NO_BUDGET'>

const FILL: Record<BarStatus, string> = {
  OK: 'bg-brand',
  WARNING: 'bg-warning',
  OVER: 'bg-destructive',
}

/**
 * Spent against planned for one category; full and red once past the plan. The outline (3:1 against the
 * card) keeps the whole bar visible when little or nothing is spent.
 */
export function BudgetBar({ percent, status, label }: { percent: number | null; status: BarStatus; label: string }) {
  const width = status === 'OVER' ? 100 : Math.min(100, Math.max(0, percent ?? 0))
  return (
    <div
      role="progressbar"
      aria-label={label}
      aria-valuemin={0}
      aria-valuemax={100}
      aria-valuenow={Math.min(100, percent ?? 0)}
      aria-valuetext={percent === null ? (status === 'OVER' ? 'Over the budget' : 'Nothing spent') : `${percent}% of the budget spent`}
      className="relative h-2.5 overflow-hidden rounded-full bg-muted ring-1 ring-foreground/50 dark:ring-foreground/40"
    >
      <div
        className={cn('absolute inset-y-0 left-0 rounded-full transition-[width] duration-500 ease-out motion-reduce:transition-none', FILL[status])}
        style={{ width: `${width}%` }}
      />
    </div>
  )
}
