import { pastel } from '@/lib/colors'

/** The category's identity colour as a small dot: the only place category colours appear. */
export function CategoryDot({ color }: { color: string | null }) {
  return (
    <span
      aria-hidden
      className="inline-block size-2.5 shrink-0 self-center rounded-full ring-1 ring-foreground/10"
      style={{ backgroundColor: pastel(color, 0.3) }}
    />
  )
}
