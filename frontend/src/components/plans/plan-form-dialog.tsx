import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { usePlanFunds, useSavePlan } from '@/hooks/queries'
import { formatMoney } from '@/lib/format'
import { freeToSetApart, overBalanceMessage, parseAmount } from '@/lib/plans'
import type { Plan } from '@/lib/types'

const toText = (n: number) => (n === 0 ? '' : String(n).replace('.', ','))

/** Create a plan (no `plan`) or edit one. */
export function PlanFormDialog({ open, onOpenChange, plan }: { open: boolean; onOpenChange: (open: boolean) => void; plan?: Plan }) {
  const save = useSavePlan()
  const funds = usePlanFunds().data
  // What this plan may hold at most: what is free now plus what it already holds (when editing).
  const free = freeToSetApart(funds)
  const maxForThisPlan = free === null ? null : free + (plan?.savedAmount ?? 0)
  const [name, setName] = useState('')
  const [target, setTarget] = useState('')
  const [saved, setSaved] = useState('')
  const [due, setDue] = useState('')
  const [error, setError] = useState<string | null>(null)

  // Filled once per opening: a refresh in the background must not replace what is being typed.
  const filled = useRef(false)
  const [version, setVersion] = useState<number>()

  useEffect(() => {
    if (!open) {
      filled.current = false
      return
    }
    if (filled.current) return
    filled.current = true
    setVersion(plan?.version)
    setName(plan?.name ?? '')
    setTarget(plan ? toText(plan.targetAmount) : '')
    setSaved(plan ? toText(plan.savedAmount) : '')
    setDue(plan?.dueDate ?? '')
    setError(null)
  }, [open, plan])

  const submit = (e: FormEvent) => {
    e.preventDefault()
    const targetAmount = parseAmount(target)
    const savedAmount = saved.trim() === '' ? 0 : parseAmount(saved)
    if (!name.trim()) return setError('Give the plan a name.')
    if (targetAmount === null || targetAmount <= 0) return setError('Enter the amount you want to save, e.g. 1.500 or 1500,50.')
    if (savedAmount === null) return setError('The amount already set apart is not a valid amount.')
    if (maxForThisPlan !== null && funds && savedAmount > maxForThisPlan + 1e-9) return setError(overBalanceMessage(funds))
    setError(null)
    save.mutate(
      { id: plan?.id, input: { name: name.trim(), targetAmount, savedAmount, dueDate: due || null, version } },
      { onSuccess: () => onOpenChange(false), onError: (err) => setError(err.message) },
    )
  }

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle>{plan ? 'Edit plan' : 'New plan'}</DialogTitle>
          <DialogDescription>{plan ? 'Change the name, the target or the due date.' : 'Something you want to save for, and how much it takes.'}</DialogDescription>
        </DialogHeader>
        <form id="plan-form" onSubmit={submit} className="flex flex-col gap-4">
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="plan-name">What are you saving for?</Label>
            <Input id="plan-name" value={name} onChange={(e) => setName(e.target.value)} maxLength={100} placeholder="Trip to Japan" autoFocus required />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div className="flex flex-col gap-1.5">
              <Label htmlFor="plan-target">Target (€)</Label>
              <Input id="plan-target" inputMode="decimal" value={target} onChange={(e) => setTarget(e.target.value)} placeholder="5.000" required />
            </div>
            <div className="flex flex-col gap-1.5">
              <Label htmlFor="plan-saved">Already set apart (€)</Label>
              <Input id="plan-saved" inputMode="decimal" value={saved} onChange={(e) => setSaved(e.target.value)} placeholder="0" />
              {maxForThisPlan !== null && <span className="text-xs text-muted-foreground">Up to {formatMoney(maxForThisPlan)}</span>}
            </div>
          </div>
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="plan-due">Due date <span className="font-normal text-muted-foreground">(optional)</span></Label>
            <div className="flex gap-2">
              <Input id="plan-due" type="date" value={due} onChange={(e) => setDue(e.target.value)} className="flex-1" />
              {due && <Button type="button" variant="ghost" onClick={() => setDue('')}>Clear</Button>}
            </div>
          </div>
          {error && <p role="alert" className="text-sm text-destructive">{error}</p>}
        </form>
        <DialogFooter>
          <Button variant="outline" onClick={() => onOpenChange(false)}>Cancel</Button>
          <Button type="submit" form="plan-form" disabled={save.isPending}>{save.isPending ? 'Saving…' : plan ? 'Save' : 'Create plan'}</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
