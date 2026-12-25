import { CalendarClockIcon, MoreHorizontalIcon, PencilIcon, PlusIcon, SparklesIcon, Trash2Icon, WalletIcon } from 'lucide-react'
import { useState } from 'react'
import { BudgetWizard } from '@/components/budget/budget-wizard'
import { CategoryBudgetRow } from '@/components/budget/category-budget-row'
import { FixedExpenseDialog } from '@/components/budget/fixed-expense-dialog'
import { LimitDialog } from '@/components/budget/limit-dialog'
import { CategoryDot } from '@/components/category-dot'
import { InfoHint } from '@/components/info-hint'
import { Money } from '@/components/money'
import { MonthSwitcher, useMonth } from '@/components/month-switcher'
import { PageHeader } from '@/components/page-header'
import { Button } from '@/components/ui/button'
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { Skeleton } from '@/components/ui/skeleton'
import { useBudget, useDeleteFixedExpense } from '@/hooks/queries'
import {
  dayLabel, fixedEquation, hasBudget, incomeEquation, limitsEquation, spentEquation, spentShare, unassignedEquation, unassignedLine,
  type Equation,
} from '@/lib/budget'
import { formatMonth } from '@/lib/format'
import type { Budget, CategoryBudget, FixedExpense } from '@/lib/types'
import { cn } from '@/lib/utils'

function Figure({ label, amount, sign, tone, equation }: {
  label: string; amount: number | null; sign?: string; tone?: 'bad'; equation: Equation
}) {
  return (
    <div className="flex min-w-0 flex-col gap-0.5">
      <span className="flex items-center gap-0.5 text-xs text-muted-foreground">
        {label}
        <InfoHint label={label.toLowerCase()} equation={equation} />
      </span>
      <span className={cn('truncate text-lg font-medium tabular', tone === 'bad' && 'text-destructive')}>
        {amount === null ? '—' : <>{sign}<Money amount={amount} dimCents={tone !== 'bad'} /></>}
      </span>
    </div>
  )
}

function Summary({ budget }: { budget: Budget }) {
  const short = budget.unassigned !== null && budget.unassigned < 0
  const share = spentShare(budget)
  return (
    <Card>
      <CardContent className="flex flex-col gap-4">
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-4">
          <Figure label="Expected income" amount={budget.expectedIncome} equation={incomeEquation(budget)} />
          <Figure label="Fixed expenses" amount={budget.fixedTotal} equation={fixedEquation(budget)} />
          <Figure label="Category limits" amount={budget.limitsTotal} equation={limitsEquation(budget)} />
          <Figure label="Left unassigned" amount={budget.unassigned} tone={short ? 'bad' : undefined} equation={unassignedEquation(budget)} />
        </div>
        <p className={cn('text-sm text-muted-foreground', short && 'text-destructive')}>{unassignedLine(budget)}</p>
        <p className="border-t pt-3 text-sm">
          Spent in {formatMonth(budget.month)}: <Money amount={budget.spent} className="font-medium" />
          {share !== null && <span className="text-muted-foreground"> of <Money amount={budget.planned} dimCents={false} /> planned</span>}{' '}
          {/* Kept together, so the ⓘ never drops onto a line of its own. */}
          <span className="inline-flex items-center gap-1 align-bottom whitespace-nowrap text-muted-foreground">
            {share !== null && `(${share}%)`}
            <InfoHint label="the share of the budget spent" equation={spentEquation(budget)} />
          </span>
        </p>
      </CardContent>
    </Card>
  )
}

function FixedExpenses({ budget, onAdd, onEdit, onDelete }: {
  budget: Budget; onAdd: () => void; onEdit: (e: FixedExpense) => void; onDelete: (e: FixedExpense) => void
}) {
  return (
    <Card>
      <CardHeader>
        <CardTitle>Fixed expenses</CardTitle>
        <CardDescription>Counted every month in their category's budget.</CardDescription>
        <CardAction>
          <Button size="sm" variant="outline" onClick={onAdd}><PlusIcon data-icon="inline-start" /> Add</Button>
        </CardAction>
      </CardHeader>
      <CardContent>
        {budget.fixedExpenses.length === 0 ? (
          <p className="text-sm text-muted-foreground">None yet. Add rent, subscriptions or anything else you pay every month.</p>
        ) : (
          <ul className="-mx-3 flex flex-col">
            {budget.fixedExpenses.map((e) => (
              <li key={e.id} className="flex items-center gap-3 rounded-xl px-3 py-2 text-sm">
                <CategoryDot color={e.categoryColor} />
                <span className="min-w-0 flex-1">
                  <span className="block truncate font-medium">{e.name}</span>
                  <span className="flex items-center gap-1 text-xs text-muted-foreground">
                    {e.categoryName ?? 'No category'}
                    {e.dayOfMonth && <><span aria-hidden>·</span><CalendarClockIcon className="size-3" aria-hidden />{dayLabel(e.dayOfMonth)}</>}
                  </span>
                </span>
                <Money amount={e.amount} />
                <DropdownMenu>
                  <DropdownMenuTrigger render={<Button variant="ghost" size="icon-sm" aria-label={`More options for ${e.name}`} />}>
                    <MoreHorizontalIcon />
                  </DropdownMenuTrigger>
                  <DropdownMenuContent align="end">
                    <DropdownMenuItem onClick={() => onEdit(e)}><PencilIcon /> Edit</DropdownMenuItem>
                    <DropdownMenuItem variant="destructive" onClick={() => onDelete(e)}><Trash2Icon /> Remove</DropdownMenuItem>
                  </DropdownMenuContent>
                </DropdownMenu>
              </li>
            ))}
            <li className="mt-1 flex justify-between border-t px-3 pt-3 text-sm font-medium">
              <span>Total per month</span>
              <Money amount={budget.fixedTotal} />
            </li>
          </ul>
        )}
      </CardContent>
    </Card>
  )
}

function Categories({ categories, onEdit }: { categories: CategoryBudget[]; onEdit: (c: CategoryBudget) => void }) {
  return (
    <Card>
      <CardHeader>
        <CardTitle>By category</CardTitle>
        <CardDescription>Spent this month against fixed expenses plus your limit. Tap one to change its limit.</CardDescription>
      </CardHeader>
      <CardContent>
        <ul className="-mx-3 flex flex-col">
          {categories.map((c) => <CategoryBudgetRow key={c.categoryId} category={c} onEdit={() => onEdit(c)} />)}
        </ul>
      </CardContent>
    </Card>
  )
}

export function BudgetPage() {
  const [month] = useMonth()
  const budget = useBudget(month)
  const remove = useDeleteFixedExpense()
  const [wizard, setWizard] = useState(false)
  const [limitFor, setLimitFor] = useState<CategoryBudget | null>(null)
  const [addingFixed, setAddingFixed] = useState(false)
  const [editingFixed, setEditingFixed] = useState<FixedExpense | null>(null)

  const data = budget.data
  const started = data ? hasBudget(data) : false

  return (
    <div className="flex max-w-3xl flex-col gap-6">
      <PageHeader
        title="My budget"
        description="What you expect to earn and spend each month, and how this month is going."
        actions={
          <>
            <MonthSwitcher />
            {started && <Button variant="outline" onClick={() => setWizard(true)}><SparklesIcon data-icon="inline-start" /> Assistant</Button>}
          </>
        }
      />

      {budget.isPending ? (
        [0, 1, 2].map((i) => <Skeleton key={i} className="h-40 w-full rounded-[1.6rem]" />)
      ) : budget.isError ? (
        <p className="text-sm text-destructive">{budget.error.message}</p>
      ) : !data || !started ? (
        <div className="flex flex-col items-center gap-3 rounded-[1.6rem] border border-dashed px-6 py-12 text-center">
          <WalletIcon className="size-8 text-muted-foreground" />
          <p className="max-w-sm text-sm text-muted-foreground">
            A few questions — what you earn, what you pay every month and how much you expect to spend on each category — and MiPisto will tell you how each month is going.
          </p>
          <Button onClick={() => setWizard(true)}><SparklesIcon data-icon="inline-start" /> Set up my budget</Button>
        </div>
      ) : (
        <>
          <Summary budget={data} />
          <Categories categories={data.categories} onEdit={setLimitFor} />
          <FixedExpenses budget={data} onAdd={() => setAddingFixed(true)} onEdit={setEditingFixed} onDelete={(e) => remove.mutate(e)} />
        </>
      )}

      {data && <BudgetWizard open={wizard} onOpenChange={setWizard} budget={data} />}
      <LimitDialog category={limitFor} fixedExpenses={data?.fixedExpenses ?? []} onOpenChange={(o) => !o && setLimitFor(null)} />
      <FixedExpenseDialog open={addingFixed} onOpenChange={setAddingFixed} />
      <FixedExpenseDialog open={editingFixed !== null} onOpenChange={(o) => !o && setEditingFixed(null)} expense={editingFixed ?? undefined} />
    </div>
  )
}
