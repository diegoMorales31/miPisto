import { useState, type FormEvent } from 'react'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { useSetCategoryLimit } from '@/hooks/queries'
import { amountText, averageHint, categoryQuestion } from '@/lib/budget'
import { parseAmount } from '@/lib/plans'
import type { CategoryBudget, FixedExpense } from '@/lib/types'

/** Change or remove one category's limit. */
export function LimitDialog({ category, fixedExpenses, onOpenChange }: {
  category: CategoryBudget | null; fixedExpenses: FixedExpense[]; onOpenChange: (open: boolean) => void
}) {
  return (
    <Dialog open={category !== null} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-md">
        {category && (
          <LimitForm key={category.categoryId} category={category} fixedExpenses={fixedExpenses} onClose={() => onOpenChange(false)} />
        )}
      </DialogContent>
    </Dialog>
  )
}

function LimitForm({ category, fixedExpenses, onClose }: { category: CategoryBudget; fixedExpenses: FixedExpense[]; onClose: () => void }) {
  const setLimit = useSetCategoryLimit()
  const [text, setText] = useState(amountText(category.limit))
  const [error, setError] = useState<string | null>(null)

  const save = (amount: number | null) =>
    setLimit.mutate({ categoryId: category.categoryId, amount }, { onSuccess: onClose, onError: (e) => setError(e.message) })

  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (text.trim() === '') return save(null)
    const amount = parseAmount(text)
    if (amount === null) return setError('Enter an amount, e.g. 250 or 250,50.')
    save(amount)
  }

  return (
    <>
      <DialogHeader>
        <DialogTitle>{category.name}</DialogTitle>
        <DialogDescription>{categoryQuestion(category, fixedExpenses)}</DialogDescription>
      </DialogHeader>
      <form id="limit-form" onSubmit={submit} className="flex flex-col gap-1.5">
        <Label htmlFor="limit-amount">Monthly limit (€)</Label>
        <Input id="limit-amount" inputMode="decimal" value={text} onChange={(e) => setText(e.target.value)} placeholder="No limit" autoFocus />
        <span className="text-xs text-muted-foreground">{averageHint(category.averageSpent)}</span>
        {error && <p role="alert" className="text-sm text-destructive">{error}</p>}
      </form>
      <DialogFooter>
        {category.limit !== null && (
          <Button variant="ghost" className="sm:mr-auto" disabled={setLimit.isPending} onClick={() => save(null)}>Remove limit</Button>
        )}
        <Button variant="outline" onClick={onClose}>Cancel</Button>
        <Button type="submit" form="limit-form" disabled={setLimit.isPending}>{setLimit.isPending ? 'Saving…' : 'Save'}</Button>
      </DialogFooter>
    </>
  )
}
