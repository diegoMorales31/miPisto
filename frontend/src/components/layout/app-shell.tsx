import { ArrowLeftRightIcon, LandmarkIcon, LayoutDashboardIcon, LogOutIcon, PiggyBankIcon, UserIcon, WalletIcon } from 'lucide-react'
import { NavLink, Outlet, useLocation } from 'react-router'
import { ThemeToggle } from '@/components/theme-toggle'
import { Button } from '@/components/ui/button'
import { useMe } from '@/hooks/queries'
import { useSyncOnOpen } from '@/hooks/use-sync-on-open'
import { signOut } from '@/lib/api'
import { cn } from '@/lib/utils'
import { MobileTabBar, type TabItem } from './mobile-tab-bar'

const NAV: TabItem[] = [
  { to: '/', label: 'Overview', icon: LayoutDashboardIcon, end: true },
  { to: '/transactions', label: 'Transactions', icon: ArrowLeftRightIcon, end: false },
  { to: '/budget', label: 'My budget', icon: WalletIcon, end: false },
  { to: '/plans', label: 'My plans', icon: PiggyBankIcon, end: false },
  { to: '/bank', label: 'Bank', icon: LandmarkIcon, end: false },
  { to: '/account', label: 'Account', icon: UserIcon, end: false },
]

function Logo() {
  return (
    <span className="flex items-center gap-2 font-heading text-base font-semibold tracking-tight">
      <img src="/favicon.svg" alt="" className="size-7" />
      MiPisto
    </span>
  )
}

/** Keeps ?month= when moving between Overview, Transactions and My budget. */
function useMonthQuery() {
  const month = new URLSearchParams(useLocation().search).get('month')
  return month ? `?month=${month}` : ''
}

export function AppShell() {
  useSyncOnOpen()
  const me = useMe()
  const monthQuery = useMonthQuery()
  const withMonth = (to: string) => (to === '/' || to === '/transactions' || to === '/budget' ? to + monthQuery : to)

  return (
    <div className="min-h-svh md:grid md:grid-cols-[15rem_1fr]">
      {/* Sidebar: tablets and up */}
      <aside className="sticky top-0 hidden h-svh flex-col bg-sidebar px-3 py-5 md:flex">
        <div className="px-2">
          <Logo />
        </div>
        <nav className="mt-8 flex flex-col gap-1" aria-label="Main">
          {NAV.map(({ to, label, icon: Icon, end }) => (
            <NavLink
              key={to}
              to={withMonth(to)}
              end={end}
              className={({ isActive }) =>
                cn(
                  'flex items-center gap-3 rounded-full px-4 py-2.5 text-sm font-medium text-sidebar-foreground/70 transition-colors hover:bg-sidebar-accent hover:text-sidebar-accent-foreground',
                  isActive && 'bg-sidebar-primary text-sidebar-primary-foreground hover:bg-sidebar-primary hover:text-sidebar-primary-foreground',
                )
              }
            >
              <Icon className="size-4" />
              {label}
            </NavLink>
          ))}
        </nav>
        <div className="mt-auto flex items-center justify-between gap-2 border-t pt-4">
          <span className="truncate px-2 text-sm text-muted-foreground">{me.data?.username}</span>
          <div className="flex">
            <ThemeToggle />
            <Button variant="ghost" size="icon" aria-label="Sign out" onClick={() => void signOut()}>
              <LogOutIcon />
            </Button>
          </div>
        </div>
      </aside>

      {/* Top bar: phones */}
      <header className="sticky top-0 z-20 flex items-center justify-between bg-background/85 px-4 py-2 pt-[max(0.5rem,env(safe-area-inset-top))] backdrop-blur md:hidden">
        <Logo />
        <ThemeToggle />
      </header>

      <main className="mx-auto w-full max-w-6xl px-4 pt-6 pb-[calc(env(safe-area-inset-bottom)+6.5rem)] md:px-8 md:py-8">
        <Outlet />
      </main>

      {/* Floating pill tabs: phones */}
      <MobileTabBar tabs={NAV} linkTo={withMonth} />
    </div>
  )
}
