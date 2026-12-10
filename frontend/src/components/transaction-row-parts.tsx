import { HandIcon } from 'lucide-react'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Tooltip, TooltipContent, TooltipTrigger } from '@/components/ui/tooltip'
import { CategoryDot } from '@/components/category-dot'
import { useCategories, useUpdateCategory } from '@/hooks/queries'
import { initial, pastel } from '@/lib/colors'
import { formatSignedMoney } from '@/lib/format'
import type { Transaction } from '@/lib/types'
import { cn } from '@/lib/utils'

export function Amount({ t, className }: { t: Transaction; className?: string }) {
  return (
    <span className={cn('tabular font-medium whitespace-nowrap', t.amount > 0 && 'text-positive', className)}>
      {formatSignedMoney(t.amount, t.currency)}
    </span>
  )
}

/** Round avatar with the payee's initial on the category's pastel colour, as in the mockups' history list. */
export function PayeeAvatar({ t }: { t: Transaction }) {
  return (
    <span
      aria-hidden
      className="flex size-10 shrink-0 items-center justify-center rounded-full text-sm font-semibold text-neutral-900"
      style={{ backgroundColor: pastel(t.categoryColor) }}
    >
      {initial(t.merchant ?? t.description)}
    </span>
  )
}

export function Payee({ t }: { t: Transaction }) {
  return (
    <div className="min-w-0">
      <div className="truncate font-medium">{t.merchant ?? t.description}</div>
      {t.merchant && <div className="truncate text-xs text-muted-foreground">{t.description}</div>}
    </div>
  )
}

/** Inline category picker; the change is learnt and applied to similar transactions. */
export function CategoryPicker({ t }: { t: Transaction }) {
  const categories = useCategories()
  const update = useUpdateCategory()
  const items = (categories.data ?? []).map((c) => ({ value: String(c.id), label: c.name }))
  return (
    <div className="flex items-center gap-1.5">
      <Select
        items={items}
        value={t.categoryId == null ? null : String(t.categoryId)}
        onValueChange={(value) => {
          if (value && Number(value) !== t.categoryId) update.mutate({ id: t.id, categoryId: Number(value) })
        }}
        disabled={update.isPending}
      >
        <SelectTrigger size="sm" className="w-40" aria-label={`Category of ${t.merchant ?? t.description}`}>
          <CategoryDot color={t.categoryColor} />
          <SelectValue placeholder="Choose…" />
        </SelectTrigger>
        <SelectContent alignItemWithTrigger={false}>
          {(categories.data ?? []).map((c) => (
            <SelectItem key={c.id} value={String(c.id)}>
              <CategoryDot color={c.color} />
              {c.name}
            </SelectItem>
          ))}
        </SelectContent>
      </Select>
      {t.manuallyCategorized && (
        <Tooltip>
          <TooltipTrigger render={<span className="text-muted-foreground" />}>
            <HandIcon className="size-3.5" aria-label="Set by you" />
          </TooltipTrigger>
          <TooltipContent>You chose this category</TooltipContent>
        </Tooltip>
      )}
    </div>
  )
}
