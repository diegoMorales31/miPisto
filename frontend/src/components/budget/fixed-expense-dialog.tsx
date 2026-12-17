import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import type { FixedExpense } from '@/lib/types'
import { FixedExpenseForm } from './fixed-expense-form'

/** Add a fixed expense (no `expense`) or edit one. */
export function FixedExpenseDialog({ open, onOpenChange, expense }: {
  open: boolean; onOpenChange: (open: boolean) => void; expense?: FixedExpense
}) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle>{expense ? 'Edit fixed expense' : 'New fixed expense'}</DialogTitle>
          <DialogDescription>Something you pay every month, like rent or a subscription. It counts in its category's budget.</DialogDescription>
        </DialogHeader>
        {open && (
          <FixedExpenseForm
            key={expense?.id ?? 'new'}
            id="fixed-expense-form"
            expense={expense}
            onSaved={() => onOpenChange(false)}
            actions={(saving) => (
              <DialogFooter className="mt-2">
                <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>Cancel</Button>
                <Button type="submit" disabled={saving}>{saving ? 'Saving…' : expense ? 'Save' : 'Add'}</Button>
              </DialogFooter>
            )}
          />
        )}
      </DialogContent>
    </Dialog>
  )
}
