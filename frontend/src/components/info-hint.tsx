import { Popover } from '@base-ui/react/popover'
import { InfoIcon } from 'lucide-react'
import type { Equation } from '@/lib/budget'
import { cn } from '@/lib/utils'

/**
 * A small ⓘ that shows how a figure is calculated: the formula in words, then the same formula with the
 * real numbers. Opens on hover with a mouse, and on tap (closed by tapping outside) on a phone.
 * The ::after makes the area that answers a tap 44 px wide without moving anything around it.
 */
export function InfoHint({ label, equation, className }: { label: string; equation: Equation; className?: string }) {
  return (
    <Popover.Root>
      <Popover.Trigger
        openOnHover
        delay={100}
        closeDelay={100}
        aria-label={`How ${label} is calculated`}
        className={cn(
          'relative after:absolute after:-inset-3 inline-flex size-5 shrink-0 items-center justify-center rounded-full text-muted-foreground outline-none transition-colors hover:text-foreground focus-visible:ring-3 focus-visible:ring-ring/50 data-popup-open:text-foreground',
          className,
        )}
      >
        <InfoIcon className="size-3.5" aria-hidden />
      </Popover.Trigger>
      <Popover.Portal>
        <Popover.Positioner side="top" sideOffset={6} collisionPadding={16} className="isolate z-50">
          <Popover.Popup className="flex max-w-xs origin-(--transform-origin) flex-col gap-1.5 rounded-xl bg-foreground px-3.5 py-2.5 text-xs text-background shadow-lg outline-none transition-[opacity,scale] data-ending-style:scale-95 data-ending-style:opacity-0 data-starting-style:scale-95 data-starting-style:opacity-0 motion-reduce:transition-none">
            <Popover.Title className="font-medium">{equation.formula}</Popover.Title>
            {equation.numbers && <p className="tabular opacity-80">{equation.numbers}</p>}
            {equation.note && <p className="opacity-60">{equation.note}</p>}
          </Popover.Popup>
        </Popover.Positioner>
      </Popover.Portal>
    </Popover.Root>
  )
}
