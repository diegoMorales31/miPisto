import { pastel } from '@/lib/colors'

/** The category's colour as a small dot, in the same pastel as the charts. */
export function CategoryDot({ color }: { color: string | null }) {
  return (
    <span
      aria-hidden
      className="inline-block size-2.5 shrink-0 self-center rounded-full ring-1 ring-foreground/10"
      style={{ backgroundColor: pastel(color) }}
    />
  )
}
