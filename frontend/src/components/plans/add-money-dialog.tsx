import { MinusIcon, PlusIcon } from 'lucide-react'
import { useEffect, useState, type FormEvent } from 'react'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { useAddMoney, usePlanFunds } from '@/hooks/queries'
import { formatMoney } from '@/lib/format'
import { freeToSetApart, overBalanceMessage, parseAmount } from '@/lib/plans'
import type { Plan } from '@/lib/types'
import { cn } from '@/lib/utils'

const QUICK = [20, 50, 100, 200]

/** Set money apart for a plan, or take some out. */
export function AddMoneyDialog({ plan, onOpenChange }: { plan: Plan | null; onOpenChange: (open: boolean) => void }) {
  const add = useAddMoney()
  const funds = usePlanFunds().data
  const free = freeToSetApart(funds)
  const [mode, setMode] = useState<'add' | 'take'>('add')
  const [amount, setAmount] = useState('')
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (plan) { setMode('add'); setAmount(''); setError(null) }
  }, [plan])

  if (!plan) return null
  const value = parseAmount(amount)
  const preview = value === null ? null : plan.savedAmount + (mode === 'add' ? value : -value)

  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (value === null || value === 0) return setError('Enter an amount, e.g. 50 or 120,50.')
    if (mode === 'take' && value > plan.savedAmount) return setError(`You can take out at most ${formatMoney(plan.savedAmount)}.`)
    if (mode === 'add' && free !== null && funds && value > free) return setError(overBalanceMessage(funds))
    setError(null)
    add.mutate({ id: plan.id, amount: mode === 'add' ? value : -value }, { onSuccess: () => onOpenChange(false), onError: (err) => setError(err.message) })
  }

  return (
    <Dialog open onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-sm">
        <DialogHeader>
          <DialogTitle>{plan.name}</DialogTitle>
          <DialogDescription>Set apart so far: {formatMoney(plan.savedAmount)} of {formatMoney(plan.targetAmount)}.</DialogDescription>
        </DialogHeader>
        <form id="money-form" onSubmit={submit} className="flex flex-col gap-4">
          <div className="grid grid-cols-2 gap-1 rounded-full bg-muted p-1" role="radiogroup" aria-label="Add or take out">
            {(['add', 'take'] as const).map((m) => (
              <button
                key={m}
                type="button"
                role="radio"
                aria-checked={mode === m}
                onClick={() => setMode(m)}
                className={cn('flex items-center justify-center gap-1.5 rounded-full py-1.5 text-sm font-medium text-muted-foreground transition-colors', mode === m && 'bg-card text-foreground shadow-sm')}
              >
                {m === 'add' ? <PlusIcon className="size-4" /> : <MinusIcon className="size-4" />}
                {m === 'add' ? 'Set apart' : 'Take out'}
              </button>
            ))}
          </div>
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="money-amount">Amount (€)</Label>
            <Input id="money-amount" inputMode="decimal" value={amount} onChange={(e) => setAmount(e.target.value)} placeholder="50" autoFocus className="text-lg" />
            <div className="flex flex-wrap gap-1.5">
              {QUICK.map((q) => (
                <Button key={q} type="button" variant="secondary" size="sm" onClick={() => setAmount(String(q))}
                  disabled={mode === 'add' && free !== null && q > free}>{q} €</Button>
              ))}
            </div>
            {mode === 'add' && (
              <p className="text-xs text-muted-foreground" data-testid="free-to-set-apart">
                {free === null ? 'Connect your bank to check this against your balance.' : <>Free to set apart: <span className="font-medium text-foreground tabular">{formatMoney(free)}</span></>}
              </p>
            )}
          </div>
          {preview !== null && value !== 0 && preview >= 0 && (
            <p className="text-sm text-muted-foreground">
              Set apart after this: <span className="font-medium text-foreground tabular">{formatMoney(preview)}</span>
            </p>
          )}
          {error && <p role="alert" className="text-sm text-destructive">{error}</p>}
        </form>
        <DialogFooter>
          <Button variant="outline" onClick={() => onOpenChange(false)}>Cancel</Button>
          <Button type="submit" form="money-form" disabled={add.isPending}>{add.isPending ? 'Saving…' : mode === 'add' ? 'Set apart' : 'Take out'}</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
