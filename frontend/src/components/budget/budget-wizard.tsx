import { PlusIcon, Trash2Icon } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { CategoryDot } from '@/components/category-dot'
import { InfoHint } from '@/components/info-hint'
import { Money } from '@/components/money'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { useDeleteFixedExpense, useSetCategoryLimit, useSetExpectedIncome } from '@/hooks/queries'
import {
  amountText, averageHint, categoryQuestion, dayLabel, fixedEquation, incomeEquation, limitsEquation, roundSuggestion, unassignedEquation,
  unassignedLine, type Equation,
} from '@/lib/budget'
import { formatMoney } from '@/lib/format'
import { parseAmount } from '@/lib/plans'
import type { Budget } from '@/lib/types'
import { cn } from '@/lib/utils'
import { FixedExpenseForm } from './fixed-expense-form'

type Step = { kind: 'income' } | { kind: 'fixed' } | { kind: 'category'; categoryId: number } | { kind: 'summary' }

/**
 * "Set up my budget": one question per screen — income, fixed expenses, then "How much do you expect to
 * spend on …?" for each spending category, and a summary. Every answer is saved as the user moves on, so
 * closing half-way keeps what was answered.
 */
export function BudgetWizard({ open, onOpenChange, budget }: { open: boolean; onOpenChange: (open: boolean) => void; budget: Budget }) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-lg">
        {open && <WizardSteps budget={budget} onDone={() => onOpenChange(false)} />}
      </DialogContent>
    </Dialog>
  )
}

/** Mounted each time the assistant opens, so it starts at step 1 with the categories in their order then. */
function WizardSteps({ budget, onDone }: { budget: Budget; onDone: () => void }) {
  // Fixed on opening, so answering (which reorders the categories by plan) does not reshuffle the steps.
  const [steps] = useState<Step[]>(() => [
    { kind: 'income' },
    { kind: 'fixed' },
    ...budget.categories.map((c) => ({ kind: 'category' as const, categoryId: c.categoryId })),
    { kind: 'summary' },
  ])
  const [index, setIndex] = useState(0)
  const step = steps[index]
  const next = () => setIndex((i) => Math.min(i + 1, steps.length - 1))
  const back = () => setIndex((i) => Math.max(i - 1, 0))

  return (
    <>
      <StepCounter index={index} total={steps.length} />
      {step.kind === 'income' && <IncomeStep key="income" budget={budget} onNext={next} />}
      {step.kind === 'fixed' && <FixedStep key="fixed" budget={budget} onBack={back} onNext={next} />}
      {step.kind === 'category' && (
        <CategoryStep key={step.categoryId} budget={budget} categoryId={step.categoryId} onBack={back} onNext={next} />
      )}
      {step.kind === 'summary' && <SummaryStep budget={budget} onBack={back} onDone={onDone} />}
    </>
  )
}

function StepCounter({ index, total }: { index: number; total: number }) {
  return (
    <div className="flex items-center gap-3 pr-8 text-xs text-muted-foreground tabular">
      <span>Step {index + 1} of {total}</span>
      <div className="h-1 flex-1 overflow-hidden rounded-full bg-muted" aria-hidden>
        <div className="h-full rounded-full bg-brand transition-[width] duration-300 motion-reduce:transition-none" style={{ width: `${((index + 1) / total) * 100}%` }} />
      </div>
    </div>
  )
}

/** An amount question: input prefilled with the current answer, or empty with the suggestion as placeholder. */
function useAmountAnswer(current: number | null) {
  const [text, setText] = useState(amountText(current))
  const [error, setError] = useState<string | null>(null)
  /** undefined when invalid (and shows why); null when left empty. */
  const read = (): number | null | undefined => {
    if (text.trim() === '') return null
    const amount = parseAmount(text)
    if (amount === null) {
      setError('Enter an amount, e.g. 250 or 250,50.')
      return undefined
    }
    setError(null)
    return amount
  }
  return { text, setText, error, setError, read }
}

function IncomeStep({ budget, onNext }: { budget: Budget; onNext: () => void }) {
  const setIncome = useSetExpectedIncome()
  const suggestion = roundSuggestion(budget.suggestedIncome)
  const answer = useAmountAnswer(budget.expectedIncome ?? (suggestion > 0 ? suggestion : null))

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const amount = answer.read()
    if (amount === undefined) return
    setIncome.mutate(amount, { onSuccess: onNext, onError: (err) => answer.setError(err.message) })
  }

  return (
    <>
      <DialogHeader>
        <DialogTitle>How much do you expect to earn each month?</DialogTitle>
        <DialogDescription>Your salary and any other regular income, after taxes. It is what your budget is shared out from.</DialogDescription>
      </DialogHeader>
      <form id="wizard-income" onSubmit={submit} className="flex flex-col gap-1.5">
        <Label htmlFor="wizard-income-amount">Monthly income (€)</Label>
        <Input id="wizard-income-amount" inputMode="decimal" value={answer.text} onChange={(e) => answer.setText(e.target.value)} placeholder="1.800" autoFocus />
        <span className="text-xs text-muted-foreground">{averageHint(budget.suggestedIncome, 'earned')}</span>
        {answer.error && <p role="alert" className="text-sm text-destructive">{answer.error}</p>}
      </form>
      <DialogFooter>
        <Button type="submit" form="wizard-income" disabled={setIncome.isPending}>{setIncome.isPending ? 'Saving…' : 'Next'}</Button>
      </DialogFooter>
    </>
  )
}

function FixedStep({ budget, onBack, onNext }: { budget: Budget; onBack: () => void; onNext: () => void }) {
  const remove = useDeleteFixedExpense()
  const [formKey, setFormKey] = useState(0)
  const [adding, setAdding] = useState(budget.fixedExpenses.length === 0)

  return (
    <>
      <DialogHeader>
        <DialogTitle>What do you pay every month?</DialogTitle>
        <DialogDescription>Rent, subscriptions, the gym, insurance… They are counted every month, so add them once.</DialogDescription>
      </DialogHeader>

      {budget.fixedExpenses.length > 0 && (
        <ul className="flex flex-col divide-y rounded-xl ring-1 ring-foreground/8">
          {budget.fixedExpenses.map((e) => (
            <li key={e.id} className="flex items-center gap-3 px-3 py-2 text-sm">
              <CategoryDot color={e.categoryColor} />
              <span className="min-w-0 flex-1">
                <span className="block truncate font-medium">{e.name}</span>
                <span className="block text-xs text-muted-foreground">
                  {[e.categoryName ?? 'No category', e.dayOfMonth ? dayLabel(e.dayOfMonth) : null].filter(Boolean).join(' · ')}
                </span>
              </span>
              <Money amount={e.amount} />
              <Button variant="ghost" size="icon-sm" aria-label={`Remove ${e.name}`} disabled={remove.isPending} onClick={() => remove.mutate(e)}>
                <Trash2Icon />
              </Button>
            </li>
          ))}
          <li className="flex justify-between px-3 py-2 text-sm font-medium">
            <span>Total</span>
            <Money amount={budget.fixedTotal} />
          </li>
        </ul>
      )}

      {adding ? (
        <FixedExpenseForm
          key={formKey}
          id="wizard-fixed"
          onSaved={() => setFormKey((k) => k + 1)}
          actions={(saving) => (
            <div className="flex justify-end gap-2">
              {budget.fixedExpenses.length > 0 && <Button type="button" variant="ghost" onClick={() => setAdding(false)}>Cancel</Button>}
              <Button type="submit" variant="outline" disabled={saving}><PlusIcon data-icon="inline-start" /> {saving ? 'Adding…' : 'Add'}</Button>
            </div>
          )}
        />
      ) : (
        <Button variant="outline" className="self-start" onClick={() => setAdding(true)}><PlusIcon data-icon="inline-start" /> Add another</Button>
      )}

      <DialogFooter>
        <Button variant="outline" onClick={onBack}>Back</Button>
        <Button onClick={onNext}>{budget.fixedExpenses.length === 0 ? 'I have none, next' : 'Next'}</Button>
      </DialogFooter>
    </>
  )
}

function CategoryStep({ budget, categoryId, onBack, onNext }: { budget: Budget; categoryId: number; onBack: () => void; onNext: () => void }) {
  const setLimit = useSetCategoryLimit()
  const category = budget.categories.find((c) => c.categoryId === categoryId)
  const answer = useAmountAnswer(category?.limit ?? null)
  if (!category) return null
  const suggestion = roundSuggestion(category.averageSpent)

  const save = (amount: number | null) =>
    setLimit.mutate({ categoryId, amount }, { onSuccess: onNext, onError: (err) => answer.setError(err.message) })

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const amount = answer.read()
    if (amount !== undefined) save(amount)
  }

  return (
    <>
      <DialogHeader>
        <DialogTitle className="flex items-center gap-2"><CategoryDot color={category.color} /> {category.name}</DialogTitle>
        <DialogDescription className="text-base text-foreground">{categoryQuestion(category, budget.fixedExpenses)}</DialogDescription>
      </DialogHeader>
      <form id="wizard-category" onSubmit={submit} className="flex flex-col gap-1.5">
        <Label htmlFor="wizard-category-amount">Monthly limit (€)</Label>
        <div className="flex gap-2">
          <Input
            id="wizard-category-amount"
            inputMode="decimal"
            value={answer.text}
            onChange={(e) => answer.setText(e.target.value)}
            placeholder={suggestion > 0 ? String(suggestion) : 'No limit'}
            className="flex-1"
            autoFocus
          />
          {suggestion > 0 && answer.text.trim() === '' && (
            <Button type="button" variant="outline" onClick={() => answer.setText(String(suggestion))}>Use {formatMoney(suggestion)}</Button>
          )}
        </div>
        <span className="text-xs text-muted-foreground">{averageHint(category.averageSpent)} Leave it empty for no limit.</span>
        {answer.error && <p role="alert" className="text-sm text-destructive">{answer.error}</p>}
      </form>
      <DialogFooter>
        <Button variant="outline" onClick={onBack}>Back</Button>
        <Button variant="ghost" onClick={onNext}>Skip</Button>
        <Button type="submit" form="wizard-category" disabled={setLimit.isPending}>{setLimit.isPending ? 'Saving…' : 'Next'}</Button>
      </DialogFooter>
    </>
  )
}

function SummaryStep({ budget, onBack, onDone }: { budget: Budget; onBack: () => void; onDone: () => void }) {
  const short = budget.unassigned !== null && budget.unassigned < 0
  const rows: [string, number | null, Equation, string?][] = [
    ['Expected income', budget.expectedIncome, incomeEquation(budget)],
    ['Fixed expenses', budget.fixedTotal, fixedEquation(budget), '−'],
    ['Category limits', budget.limitsTotal, limitsEquation(budget), '−'],
  ]
  return (
    <>
      <DialogHeader>
        <DialogTitle>Your monthly budget</DialogTitle>
        <DialogDescription>You can change any of it later from the My budget page.</DialogDescription>
      </DialogHeader>
      <dl className="flex flex-col gap-2 text-sm">
        {rows.map(([label, amount, equation, sign]) => (
          <div key={label} className="flex justify-between">
            <dt className="flex items-center gap-0.5 text-muted-foreground">{label}<InfoHint label={label.toLowerCase()} equation={equation} /></dt>
            <dd className="tabular">{amount === null ? '—' : <>{sign}<Money amount={amount} /></>}</dd>
          </div>
        ))}
        <div className="flex justify-between border-t pt-2 font-medium">
          <dt className="flex items-center gap-0.5">Left unassigned<InfoHint label="left unassigned" equation={unassignedEquation(budget)} /></dt>
          <dd className={cn('tabular', short && 'text-destructive')}>{budget.unassigned === null ? '—' : <Money amount={budget.unassigned} dimCents={!short} />}</dd>
        </div>
      </dl>
      <p className={cn('text-sm text-muted-foreground', short && 'text-destructive')}>{unassignedLine(budget)}</p>
      <DialogFooter>
        <Button variant="outline" onClick={onBack}>Back</Button>
        <Button onClick={onDone}>Done</Button>
      </DialogFooter>
    </>
  )
}
