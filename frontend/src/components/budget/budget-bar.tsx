import type { BudgetStatus } from '@/lib/types'
import { cn } from '@/lib/utils'

const FILL: Record<BudgetStatus, string> = {
  OK: 'bg-brand',
  WARNING: 'bg-warning',
  OVER: 'bg-destructive',
  NO_BUDGET: 'bg-muted-foreground/30',
}

/** Spent against planned for one category; full and red once past the plan. */
export function BudgetBar({ percent, status, label }: { percent: number | null; status: BudgetStatus; label: string }) {
  const width = status === 'OVER' ? 100 : Math.min(100, Math.max(0, percent ?? 0))
  return (
    <div
      role="progressbar"
      aria-label={label}
      aria-valuemin={0}
      aria-valuemax={100}
      aria-valuenow={Math.min(100, percent ?? 0)}
      aria-valuetext={percent === null ? 'No budget' : `${percent}% of the budget spent`}
      className="relative h-2.5 overflow-hidden rounded-full bg-muted ring-1 ring-foreground/5"
    >
      <div
        className={cn('absolute inset-y-0 left-0 rounded-full transition-[width] duration-500 ease-out motion-reduce:transition-none', FILL[status])}
        style={{ width: `${width}%` }}
      />
    </div>
  )
}
