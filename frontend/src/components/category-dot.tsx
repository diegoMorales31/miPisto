export function CategoryDot({ color }: { color: string | null }) {
  return (
    <span
      aria-hidden
      className="inline-block size-2.5 shrink-0 self-center rounded-full ring-1 ring-black/5"
      style={{ backgroundColor: color ?? '#9E9E9E' }}
    />
  )
}
