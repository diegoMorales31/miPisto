import { splitMoney } from '@/lib/format'
import { cn } from '@/lib/utils'

/**
 * An amount with the cents and currency dimmed, e.g. 30.890,60 € with ",60 €" dimmed but still readable (4.5:1).
 * On grey or red text, which has no contrast to spare, pass dimCents={false}.
 */
export function Money({ amount, currency = 'EUR', className, dimCents = true }: {
  amount: number; currency?: string; className?: string; dimCents?: boolean
}) {
  const { main, rest } = splitMoney(amount, currency)
  return (
    <span className={cn('tabular', className)}>
      {main}
      <span className={cn(dimCents && 'opacity-65')}>{rest}</span>
    </span>
  )
}
