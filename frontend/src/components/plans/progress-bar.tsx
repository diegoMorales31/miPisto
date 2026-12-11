import { cn } from '@/lib/utils'

/**
 * The plan's loading bar, after the mockup: 0% and 100% at the ends, the percentage above the fill
 * point, a solid accent fill with a bright edge marker. Animates as money is added (not with reduce motion).
 */
export function PlanProgressBar({ progress, name }: { progress: number; name: string }) {
  const p = Math.min(100, Math.max(0, progress))
  // Keep the moving label inside the bar's width near the ends.
  const labelLeft = `clamp(1rem, ${p}%, calc(100% - 1rem))`
  return (
    <div className="flex flex-col gap-1.5">
      <div className="flex items-baseline justify-between text-xs text-muted-foreground">
        <span>Progress</span>
      </div>
      <div className="relative h-4 text-[0.7rem] text-muted-foreground tabular">
        <span className="absolute left-0">0%</span>
        <span
          className={cn('absolute -translate-x-1/2 font-semibold text-foreground transition-[left] duration-500 motion-reduce:transition-none', (p < 8 || p > 92) && 'hidden')}
          style={{ left: labelLeft }}
        >
          {p}%
        </span>
        <span className="absolute right-0">100%</span>
      </div>
      <div
        role="progressbar"
        aria-label={`${name}: saved`}
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={p}
        aria-valuetext={`${p}% saved`}
        className="relative h-3.5 overflow-hidden rounded-full bg-muted ring-1 ring-foreground/5"
      >
        <div
          className="absolute inset-y-0 left-0 rounded-full bg-brand transition-[width] duration-500 ease-out motion-reduce:transition-none"
          style={{ width: `${p}%` }}
        >
          {p > 0 && p < 100 && <span aria-hidden className="absolute inset-y-0 right-0 w-0.5 bg-white/90" />}
        </div>
      </div>
    </div>
  )
}
