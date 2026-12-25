import { CategoryDot } from '@/components/category-dot'
import { InfoHint } from '@/components/info-hint'
import { categoryEquation, categoryLine } from '@/lib/budget'
import type { CategoryBudget } from '@/lib/types'
import { cn } from '@/lib/utils'
import { BudgetBar } from './budget-bar'

/**
 * One category: name, spent against plan, and a button to change its limit. The ⓘ sits beside the row
 * button rather than inside it, so opening it never opens the limit dialog.
 * items-stretch is needed: Safari up to iOS 18 aligns the contents of a button to the start, which leaves the bar with no width.
 */
export function CategoryBudgetRow({ category, onEdit }: { category: CategoryBudget; onEdit: () => void }) {
  const { status } = category
  return (
    <li className="relative">
      <InfoHint label={`${category.name} percentage`} equation={categoryEquation(category)} className="absolute top-3 right-3 z-10" />
      <button
        type="button"
        onClick={onEdit}
        aria-label={`${category.name}: ${categoryLine(category)}. Change the limit`}
        className="flex w-full flex-col items-stretch gap-2 rounded-xl px-3 py-3 text-left outline-none transition-colors hover:bg-accent focus-visible:ring-3 focus-visible:ring-ring/50"
      >
        <span className="flex items-center justify-between gap-3 pr-6">
          <span className="flex min-w-0 items-center gap-2 font-medium">
            <CategoryDot color={category.color} />
            <span className="truncate">{category.name}</span>
          </span>
          {category.percent !== null && (
            <span className={cn('text-sm tabular text-muted-foreground', status === 'WARNING' && 'text-warning', status === 'OVER' && 'text-destructive')}>
              {category.percent}%
            </span>
          )}
        </span>
        {status !== 'NO_BUDGET' && <BudgetBar percent={category.percent} status={status} label={`${category.name}: spent`} />}
        <span className={cn('text-xs text-muted-foreground tabular', status === 'OVER' && 'text-destructive')}>{categoryLine(category)}</span>
      </button>
    </li>
  )
}
