import { useState, type FormEvent, type ReactNode } from 'react'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { useCategories, useSaveFixedExpense } from '@/hooks/queries'
import { amountText, parseDay } from '@/lib/budget'
import { parseAmount } from '@/lib/plans'
import type { FixedExpense } from '@/lib/types'

const NONE = 'none'

/**
 * Name, amount, category and day of a fixed expense. Used by the dialog and inside the assistant;
 * `actions` renders the buttons (given whether it is saving). Mount it with a new key to start over.
 */
export function FixedExpenseForm({ id, expense, onSaved, actions }: {
  id: string; expense?: FixedExpense; onSaved: () => void; actions: (saving: boolean) => ReactNode
}) {
  const save = useSaveFixedExpense()
  const categories = (useCategories().data ?? []).filter((c) => c.type === 'SPENDING')
  const [name, setName] = useState(expense?.name ?? '')
  const [amount, setAmount] = useState(amountText(expense?.amount ?? null))
  const [category, setCategory] = useState(expense?.categoryId != null ? String(expense.categoryId) : NONE)
  const [day, setDay] = useState(expense?.dayOfMonth != null ? String(expense.dayOfMonth) : '')
  const [error, setError] = useState<string | null>(null)

  const items = [{ value: NONE, label: 'No category' }, ...categories.map((c) => ({ value: String(c.id), label: c.name }))]

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const value = parseAmount(amount)
    const dayOfMonth = parseDay(day)
    if (!name.trim()) return setError('Give it a name, e.g. Rent.')
    if (value === null || value <= 0) return setError('Enter what you pay each month, e.g. 600 or 12,99.')
    if (dayOfMonth === undefined) return setError('The day must be between 1 and 31, or left empty.')
    setError(null)
    save.mutate(
      { id: expense?.id, input: { name: name.trim(), amount: value, categoryId: category === NONE ? null : Number(category), dayOfMonth } },
      { onSuccess: onSaved, onError: (err) => setError(err.message) },
    )
  }

  return (
    <form id={id} onSubmit={submit} className="flex flex-col gap-3">
      <div className="grid grid-cols-[1fr_7rem] gap-3">
        <div className="flex min-w-0 flex-col gap-1.5">
          <Label htmlFor={`${id}-name`}>Name</Label>
          <Input id={`${id}-name`} value={name} onChange={(e) => setName(e.target.value)} maxLength={100} placeholder="Rent" />
        </div>
        <div className="flex flex-col gap-1.5">
          <Label htmlFor={`${id}-amount`}>Per month (€)</Label>
          <Input id={`${id}-amount`} inputMode="decimal" value={amount} onChange={(e) => setAmount(e.target.value)} placeholder="600" />
        </div>
      </div>
      <div className="grid grid-cols-[1fr_7rem] gap-3">
        <div className="flex min-w-0 flex-col gap-1.5">
          <Label htmlFor={`${id}-category`}>Category</Label>
          <Select items={items} value={category} onValueChange={(v) => setCategory(v ?? NONE)}>
            <SelectTrigger id={`${id}-category`} className="w-full">
              <SelectValue />
            </SelectTrigger>
            <SelectContent alignItemWithTrigger={false} className="max-h-72">
              {items.map((i) => <SelectItem key={i.value} value={i.value}>{i.label}</SelectItem>)}
            </SelectContent>
          </Select>
        </div>
        <div className="flex flex-col gap-1.5">
          <Label htmlFor={`${id}-day`}>Day <span className="font-normal text-muted-foreground">(optional)</span></Label>
          <Input id={`${id}-day`} inputMode="numeric" value={day} onChange={(e) => setDay(e.target.value)} placeholder="1" />
        </div>
      </div>
      {error && <p role="alert" className="text-sm text-destructive">{error}</p>}
      {actions(save.isPending)}
    </form>
  )
}
