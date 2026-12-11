import { PiggyBankIcon, PlusIcon } from 'lucide-react'
import { useState } from 'react'
import { PageHeader } from '@/components/page-header'
import { AddMoneyDialog } from '@/components/plans/add-money-dialog'
import { PlanCard } from '@/components/plans/plan-card'
import { PlanFormDialog } from '@/components/plans/plan-form-dialog'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Skeleton } from '@/components/ui/skeleton'
import { useDeletePlan, usePlans } from '@/hooks/queries'
import { formatMoney } from '@/lib/format'
import type { Plan } from '@/lib/types'

export function PlansPage() {
  const plans = usePlans()
  const remove = useDeletePlan()
  const [creating, setCreating] = useState(false)
  const [editing, setEditing] = useState<Plan | null>(null)
  const [adding, setAdding] = useState<Plan | null>(null)
  const [deleting, setDeleting] = useState<Plan | null>(null)

  const list = plans.data ?? []
  const totalSaved = list.reduce((sum, p) => sum + p.savedAmount, 0)

  return (
    <div className="flex max-w-3xl flex-col gap-6">
      <PageHeader
        title="My plans"
        description={list.length > 0 ? `${formatMoney(totalSaved)} set apart across ${list.length} plan${list.length === 1 ? '' : 's'}.` : 'Save towards the things you want.'}
      />

      {/* "Agregar / Nueva meta" card from the mockup */}
      <button
        type="button"
        onClick={() => setCreating(true)}
        className="group flex min-h-24 items-end justify-between rounded-[1.6rem] bg-card p-5 text-left text-foreground ring-1 ring-foreground/8 transition-[background-color,transform] outline-none hover:bg-accent focus-visible:ring-3 focus-visible:ring-ring/50 active:scale-[0.99]"
      >
        <span className="flex flex-col">
          <span className="text-sm text-muted-foreground">Add</span>
          <span className="text-xl font-semibold">New plan</span>
        </span>
        <span className="flex size-10 items-center justify-center rounded-full border-2 border-foreground/80 transition-transform group-hover:rotate-90 motion-reduce:transition-none">
          <PlusIcon className="size-5" />
        </span>
      </button>

      <section className="flex flex-col gap-4" aria-labelledby="plans-heading">
        <h2 id="plans-heading" className="text-xl font-light tracking-tight">Your plans</h2>
        {plans.isPending ? (
          [0, 1].map((i) => <Skeleton key={i} className="h-48 w-full rounded-[1.6rem]" />)
        ) : plans.isError ? (
          <p className="text-sm text-destructive">{plans.error.message}</p>
        ) : list.length === 0 ? (
          <div className="flex flex-col items-center gap-3 rounded-[1.6rem] border border-dashed px-6 py-12 text-center">
            <PiggyBankIcon className="size-8 text-muted-foreground" />
            <p className="max-w-sm text-sm text-muted-foreground">
              No plans yet. Create one for something you want, like a trip or an emergency fund, and track the money you set apart for it.
            </p>
            <Button onClick={() => setCreating(true)}><PlusIcon data-icon="inline-start" /> Create your first plan</Button>
          </div>
        ) : (
          list.map((p) => (
            <PlanCard key={p.id} plan={p} onAddMoney={() => setAdding(p)} onEdit={() => setEditing(p)} onDelete={() => setDeleting(p)} />
          ))
        )}
      </section>

      <PlanFormDialog open={creating} onOpenChange={setCreating} />
      <PlanFormDialog open={editing !== null} onOpenChange={(o) => !o && setEditing(null)} plan={editing ?? undefined} />
      <AddMoneyDialog plan={adding} onOpenChange={(o) => !o && setAdding(null)} />

      <Dialog open={deleting !== null} onOpenChange={(o) => !o && setDeleting(null)}>
        <DialogContent className="sm:max-w-sm">
          <DialogHeader>
            <DialogTitle>Delete "{deleting?.name}"?</DialogTitle>
            <DialogDescription>The plan and its record of {deleting && formatMoney(deleting.savedAmount)} set apart will be removed. Your bank money is not touched.</DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <Button variant="outline" onClick={() => setDeleting(null)}>Keep it</Button>
            <Button
              variant="destructive"
              disabled={remove.isPending}
              onClick={() => deleting && remove.mutate(deleting, { onSuccess: () => setDeleting(null) })}
            >
              Delete plan
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  )
}
