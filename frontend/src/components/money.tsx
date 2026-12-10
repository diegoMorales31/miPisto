import { splitMoney } from '@/lib/format'
import { cn } from '@/lib/utils'

/** An amount with the cents and currency dimmed, e.g. 30.890,60 € with ",60 €" at lower contrast. */
export function Money({ amount, currency = 'EUR', className }: { amount: number; currency?: string; className?: string }) {
  const { main, rest } = splitMoney(amount, currency)
  return (
    <span className={cn('tabular', className)}>
      {main}
      <span className="opacity-45">{rest}</span>
    </span>
  )
}
