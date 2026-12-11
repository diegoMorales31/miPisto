import type { LucideIcon } from 'lucide-react'
import { NavLink, useLocation } from 'react-router'
import { cn } from '@/lib/utils'

export interface TabItem {
  to: string
  label: string
  icon: LucideIcon
  end: boolean
}

/** Grid weights: the active tab gets room for its label, the others show only their icon. */
const ACTIVE_WEIGHT = 2.4
const IDLE_WEIGHT = 1

function activeIndex(tabs: TabItem[], pathname: string): number {
  const index = tabs.findIndex((t) => (t.end ? pathname === t.to : pathname.startsWith(t.to)))
  return index < 0 ? 0 : index
}

/**
 * Phone navigation: a pill floating above the bottom edge (clear of the home indicator), with a
 * capsule that slides to the active tab. Columns and capsule are sized from the same weights, so
 * both move together with plain CSS transitions; "reduce motion" turns the animation off.
 */
export function MobileTabBar({ tabs, linkTo }: { tabs: TabItem[]; linkTo: (to: string) => string }) {
  const { pathname } = useLocation()
  const active = activeIndex(tabs, pathname)
  const weights = tabs.map((_, i) => (i === active ? ACTIVE_WEIGHT : IDLE_WEIGHT))
  const total = weights.reduce((a, b) => a + b, 0)
  const offset = weights.slice(0, active).reduce((a, b) => a + b, 0)

  return (
    <nav
      aria-label="Main"
      className="fixed inset-x-4 bottom-[calc(env(safe-area-inset-bottom)+0.75rem)] z-30 mx-auto max-w-md md:hidden"
    >
      <div className="relative rounded-full bg-card/95 p-1.5 ring-1 shadow-[0_8px_24px_rgba(0,0,0,0.06)] ring-foreground/8 backdrop-blur dark:shadow-[0_8px_24px_rgba(0,0,0,0.4)]">
        {/* Sliding capsule behind the active tab */}
        <span
          aria-hidden
          className="absolute inset-y-1.5 rounded-full bg-primary shadow-sm transition-[left,width] duration-300 ease-out motion-reduce:transition-none"
          style={{
            left: `calc(0.375rem + (100% - 0.75rem) * ${offset / total})`,
            width: `calc((100% - 0.75rem) * ${weights[active] / total})`,
          }}
        />
        <ul
          className="relative grid transition-[grid-template-columns] duration-300 ease-out motion-reduce:transition-none"
          style={{ gridTemplateColumns: weights.map((w) => `${w}fr`).join(' ') }}
        >
          {tabs.map(({ to, label, icon: Icon, end }, i) => {
            const isActive = i === active
            return (
              <li key={to} className="min-w-0">
                <NavLink
                  to={linkTo(to)}
                  end={end}
                  aria-label={label}
                  className={cn(
                    'flex h-11 items-center justify-center gap-1.5 rounded-full px-2 text-sm font-medium transition-colors duration-300 outline-none focus-visible:ring-3 focus-visible:ring-ring/50',
                    isActive ? 'text-primary-foreground' : 'text-muted-foreground active:text-foreground',
                  )}
                >
                  <Icon className="size-5 shrink-0" aria-hidden />
                  <span
                    aria-hidden
                    className={cn(
                      'truncate transition-opacity duration-200 motion-reduce:transition-none',
                      isActive ? 'opacity-100' : 'sr-only opacity-0',
                    )}
                  >
                    {label}
                  </span>
                </NavLink>
              </li>
            )
          })}
        </ul>
      </div>
    </nav>
  )
}
