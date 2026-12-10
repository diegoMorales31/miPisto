import { ChevronLeftIcon, ChevronRightIcon } from 'lucide-react'
import { useSearchParams } from 'react-router'
import { Button } from '@/components/ui/button'
import { formatMonth } from '@/lib/format'
import { addMonths, currentMonth, parseMonth } from '@/lib/month'

/** The month shown on the page, kept in ?month= so it survives reloads and can be linked. */
export function useMonth() {
  const [params, setParams] = useSearchParams()
  const month = parseMonth(params.get('month'))
  const setMonth = (next: string) =>
    setParams((p) => {
      const copy = new URLSearchParams(p)
      if (next === currentMonth()) copy.delete('month')
      else copy.set('month', next)
      return copy
    })
  return [month, setMonth] as const
}

export function MonthSwitcher() {
  const [month, setMonth] = useMonth()
  const atCurrent = month >= currentMonth()
  return (
    <div className="flex items-center gap-1 rounded-full border bg-card p-0.5">
      <Button variant="ghost" size="icon" aria-label="Previous month" onClick={() => setMonth(addMonths(month, -1))}>
        <ChevronLeftIcon />
      </Button>
      <span className="min-w-32 text-center text-sm font-medium" aria-live="polite">
        {formatMonth(month)}
      </span>
      <Button
        variant="ghost"
        size="icon"
        aria-label="Next month"
        disabled={atCurrent}
        onClick={() => setMonth(addMonths(month, 1))}
      >
        <ChevronRightIcon />
      </Button>
    </div>
  )
}
