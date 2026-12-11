import { CalendarIcon, CheckCircle2Icon, MoreHorizontalIcon, PencilIcon, PlusIcon, Trash2Icon } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle, CardAction } from '@/components/ui/card'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { formatMoney } from '@/lib/format'
import { dueIn, formatDueDate, planStatusLine } from '@/lib/plans'
import type { Plan } from '@/lib/types'
import { cn } from '@/lib/utils'
import { PlanProgressBar } from './progress-bar'

function Figure({ label, value, hint, tone }: { label: string; value: string; hint?: string; tone?: 'bad' }) {
  return (
    <div className="flex min-w-0 flex-col gap-0.5">
      <span className="text-xs text-muted-foreground">{label}</span>
      <span className={cn('truncate font-medium tabular', tone === 'bad' && 'text-destructive')}>{value}</span>
      {hint && <span className={cn('text-xs text-muted-foreground', tone === 'bad' && 'text-destructive/80')}>{hint}</span>}
    </div>
  )
}

/** One plan, laid out like the mockup's savings-goal card. */
export function PlanCard({ plan, onAddMoney, onEdit, onDelete }: {
  plan: Plan; onAddMoney: () => void; onEdit: () => void; onDelete: () => void
}) {
  const overdue = plan.status === 'OVERDUE'
  const reached = plan.status === 'REACHED'
  return (
    <Card className="min-w-0">
      <CardHeader className="border-b pb-3">
        <CardTitle className="flex min-w-0 items-center gap-2 text-base">
          <span className="truncate">{plan.name}</span>
          {reached && <Badge variant="secondary" className="shrink-0"><CheckCircle2Icon className="text-positive" /> Goal reached</Badge>}
          {overdue && <Badge variant="destructive" className="shrink-0">Overdue</Badge>}
        </CardTitle>
        <CardAction>
          <DropdownMenu>
            <DropdownMenuTrigger render={<Button variant="ghost" size="icon-sm" aria-label={`More options for ${plan.name}`} />}>
              <MoreHorizontalIcon />
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end">
              <DropdownMenuItem onClick={onEdit}><PencilIcon /> Edit</DropdownMenuItem>
              <DropdownMenuItem variant="destructive" onClick={onDelete}><Trash2Icon /> Delete</DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        </CardAction>
      </CardHeader>
      <CardContent className="flex flex-col gap-4">
        <PlanProgressBar progress={plan.progress} name={plan.name} />
        <div className="grid grid-cols-3 gap-3 text-sm">
          <Figure label="Target" value={formatMoney(plan.targetAmount)} />
          <Figure label="Saved" value={formatMoney(plan.savedAmount)} />
          {plan.dueDate ? (
            <Figure label="Due date" value={formatDueDate(plan.dueDate)} hint={plan.daysLeft !== null && !reached ? dueIn(plan.daysLeft) : undefined} tone={overdue ? 'bad' : undefined} />
          ) : (
            <Figure label="Due date" value="—" />
          )}
        </div>
        <div className="flex flex-wrap items-center justify-between gap-3">
          <p className={cn('min-w-0 flex-1 text-sm text-muted-foreground', reached && 'text-positive', overdue && 'text-destructive')}>
            {!reached && plan.dueDate && <CalendarIcon className="mr-1.5 inline size-3.5 -translate-y-px" />}
            {planStatusLine(plan)}
          </p>
          <Button size="sm" variant={reached ? 'outline' : 'default'} onClick={onAddMoney}>
            <PlusIcon data-icon="inline-start" /> {reached ? 'Adjust' : 'Add money'}
          </Button>
        </div>
      </CardContent>
    </Card>
  )
}
