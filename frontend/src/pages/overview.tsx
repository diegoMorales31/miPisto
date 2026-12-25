import { ArrowDownLeftIcon, ArrowRightIcon, ArrowUpRightIcon, LandmarkIcon, ListIcon, RefreshCwIcon } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { CategoryColumns } from '@/components/charts/category-columns'
import { TrendBar } from '@/components/charts/trend-bar'
import { Money } from '@/components/money'
import { MonthSwitcher, useMonth } from '@/components/month-switcher'
import { Amount, Payee, PayeeAvatar } from '@/components/transaction-row-parts'
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { useBalance, useMe, usePlanFunds, useSummary, useSync, useTransactions } from '@/hooks/queries'
import { formatDateTime, formatDay, formatMoney, formatMonth, formatSignedMoney } from '@/lib/format'
import { currentMonth } from '@/lib/month'
import { cn } from '@/lib/utils'

function greeting(hour = new Date().getHours()): string {
  if (hour < 6) return 'Good night'
  if (hour < 13) return 'Good morning'
  if (hour < 20) return 'Good afternoon'
  return 'Good evening'
}

/** "Set apart for plans" and "Free to spend" under the balance; hidden without plans or a known balance. */
function PlanFundsLines() {
  const funds = usePlanFunds().data
  if (!funds || funds.balance === null || funds.free === null || funds.setApart <= 0) return null
  const over = funds.free < 0
  return (
    <dl className="mt-2 flex flex-col gap-1 border-t border-foreground/8 pt-3 text-sm">
      <div className="flex items-baseline justify-between gap-3">
        <dt className="text-muted-foreground">Set apart for plans</dt>
        <dd className="tabular">−{formatMoney(funds.setApart)}</dd>
      </div>
      <div className="flex items-baseline justify-between gap-3">
        <dt className="font-medium">Free to spend</dt>
        <dd className={cn('font-semibold tabular', over && 'text-negative')}>{over ? `−${formatMoney(-funds.free)}` : formatMoney(funds.free)}</dd>
      </div>
      {over && <p className="text-xs text-negative">More set apart than in your account. Take some money out of a plan.</p>}
    </dl>
  )
}

/** The balance card inside the hero: label, big amount with dimmed cents, when it was last updated. */
function BalanceCard() {
  const balance = useBalance()
  const data = balance.data
  return (
    <div className="flex flex-col gap-1 rounded-[1.4rem] bg-hero-card p-5 text-hero-card-foreground">
      <span className="text-sm opacity-70">{data && data.accounts.length > 1 ? `Balance · ${data.accounts.length} accounts` : 'Available balance'}</span>
      {balance.isPending ? (
        <Skeleton className="h-10 w-48 bg-background" />
      ) : !data || data.empty ? (
        <Link to="/bank" className="mt-1 inline-flex items-center gap-2 self-start rounded-full bg-primary px-4 py-2 text-sm font-medium text-primary-foreground transition-colors hover:bg-primary/85">
          <LandmarkIcon className="size-4" /> Connect your bank
        </Link>
      ) : (
        <>
          {Object.entries(data.totals).map(([currency, amount]) => (
            <Money key={currency} amount={amount} currency={currency} className="text-4xl font-semibold tracking-tight sm:text-5xl" />
          ))}
          {data.accessExpired && (
            <p className="text-xs text-negative">
              Bank access expired: this is the last balance received.{' '}
              <Link to="/bank" className="font-medium underline underline-offset-2">Reconnect</Link>
            </p>
          )}
          <PlanFundsLines />
          {data.updatedAt && <span className="mt-1 text-xs opacity-55">Updated {formatDateTime(data.updatedAt)}</span>}
        </>
      )}
    </div>
  )
}

function FlowTile({ label, amount, direction }: { label: string; amount?: number; direction: 'in' | 'out' }) {
  const Icon = direction === 'in' ? ArrowDownLeftIcon : ArrowUpRightIcon
  return (
    <div className="flex flex-col gap-3 rounded-[1.4rem] bg-hero-card p-4 text-hero-card-foreground">
      <span className="flex items-center gap-2 text-sm opacity-80">
        <span className={cn('flex size-7 items-center justify-center rounded-full bg-background', direction === 'in' ? 'text-positive' : 'text-negative')}>
          <Icon className="size-4" />
        </span>
        {label}
      </span>
      {amount === undefined ? <Skeleton className="h-7 w-28 bg-background" /> : <Money amount={amount} className="text-xl font-medium" />}
    </div>
  )
}

/** Quick-action tile, after the mockups' "Agregar Gasto / Agregar Ingreso / Ver Transacción". */
function ActionTile({ kicker, title, icon, to, onClick, busy }: {
  kicker: string; title: string; icon: ReactNode; to?: string; onClick?: () => void; busy?: boolean
}) {
  const body = (
    <>
      <span className="self-end text-muted-foreground">{icon}</span>
      <span className="mt-auto text-xs text-muted-foreground">{kicker}</span>
      <span className="text-base font-semibold leading-tight">{title}</span>
    </>
  )
  const className =
    'flex min-h-28 min-w-0 flex-col rounded-[1.4rem] bg-card px-3 py-4 text-left sm:px-4 ring-1 ring-foreground/10 transition-colors hover:bg-accent focus-visible:outline-3 focus-visible:outline-ring/50 disabled:opacity-60'
  return to ? (
    <Link to={to} className={className}>{body}</Link>
  ) : (
    <button type="button" className={className} onClick={onClick} disabled={busy}>{body}</button>
  )
}

export function OverviewPage() {
  const [month] = useMonth()
  const me = useMe()
  const summary = useSummary(month)
  const transactions = useTransactions(month)
  const sync = useSync()
  const s = summary.data
  const recent = transactions.data?.transactions.slice(0, 5) ?? []
  const isCurrent = month === currentMonth()

  return (
    <div className="flex flex-col gap-5">
      {/* Hero: a plain card; the balance figure is the moment, not the surface */}
      <section className="flex flex-col gap-4 rounded-[2rem] bg-hero p-5 text-hero-foreground ring-1 ring-foreground/8 sm:p-6" aria-label="Summary">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <h1 className="font-heading text-3xl leading-tight font-light tracking-tight sm:text-4xl">
            {greeting()},<br />
            <span className="font-semibold">{me.data?.username ?? '…'}!</span>
          </h1>
          <div className="rounded-full bg-hero-pill text-hero-pill-foreground [&_button]:text-hero-pill-foreground [&>div]:border-0 [&>div]:bg-transparent">
            <MonthSwitcher />
          </div>
        </div>
        <BalanceCard />
        <div className="grid grid-cols-2 gap-3">
          <FlowTile label={isCurrent ? 'Money in' : `In · ${formatMonth(month)}`} amount={s?.income} direction="in" />
          <FlowTile label={isCurrent ? 'Money out' : `Out · ${formatMonth(month)}`} amount={s?.spent} direction="out" />
        </div>
        {s && (
          <p className="text-sm text-hero-muted">
            Net this month <span className={cn('font-semibold tabular', 'text-hero-foreground')}>{formatSignedMoney(s.net)}</span>
          </p>
        )}
        {s?.otherCurrencies.map((c) => (
          <p key={c.currency} className="text-sm text-hero-muted">
            Not included, in {c.currency}: <span className="tabular">{formatMoney(c.income, c.currency)}</span> in,{' '}
            <span className="tabular">{formatMoney(c.spent, c.currency)}</span> out
          </p>
        ))}
      </section>

      {/* Phones: the middle column takes the width "Transactions" needs. */}
      <div className="grid grid-cols-[minmax(0,1fr)_auto_minmax(0,1fr)] gap-3 sm:grid-cols-3">
        <ActionTile kicker="Fetch new" title="Sync" icon={<RefreshCwIcon className={cn('size-5', sync.isPending && 'animate-spin')} />} onClick={() => sync.mutate()} busy={sync.isPending} />
        <ActionTile kicker="See all" title="Transactions" icon={<ListIcon className="size-5" />} to={`/transactions${month === currentMonth() ? '' : `?month=${month}`}`} />
        <ActionTile kicker="Manage" title="Bank" icon={<LandmarkIcon className="size-5" />} to="/bank" />
      </div>

      {/* grid-cols-1: on phones the column must not grow to fit long text or the chart canvas.
          Desktop: spending report and trend share a row; history spans the full width below. */}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-5">
        <Card className="min-w-0 lg:col-span-2">
          <CardHeader>
            <CardTitle className="text-base">Spending report</CardTitle>
            <CardDescription>Share of this month's spending per category.</CardDescription>
          </CardHeader>
          <CardContent>
            {!s ? (
              <Skeleton className="h-36 w-full rounded-2xl" />
            ) : s.byCategory.length === 0 ? (
              <p className="py-10 text-center text-sm text-muted-foreground">Nothing spent this month yet.</p>
            ) : (
              <CategoryColumns categories={s.byCategory} />
            )}
          </CardContent>
        </Card>


        <Card className="min-w-0 lg:col-span-3">
          <CardHeader>
            <CardTitle className="text-base">Last 6 months</CardTitle>
            <CardDescription>Income against spending, month by month.</CardDescription>
          </CardHeader>
          <CardContent>{s ? <TrendBar trend={s.trend} /> : <Skeleton className="h-64 w-full rounded-2xl" />}</CardContent>
        </Card>

        <Card className="min-w-0 lg:col-span-5">
          <CardHeader>
            <CardTitle className="text-base">Transaction history</CardTitle>
            <CardAction>
              <Link to={`/transactions${month === currentMonth() ? '' : `?month=${month}`}`} className="inline-flex items-center gap-1 text-sm font-medium text-muted-foreground transition-colors hover:text-foreground">
                See all <ArrowRightIcon className="size-3.5" />
              </Link>
            </CardAction>
          </CardHeader>
          <CardContent>
            {transactions.isPending ? (
              <div className="flex flex-col gap-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-11 w-full rounded-2xl" />)}</div>
            ) : recent.length === 0 ? (
              <p className="py-6 text-center text-sm text-muted-foreground">No transactions this month. Press Sync to import.</p>
            ) : (
              <ul className="flex flex-col gap-1">
                {recent.map((t) => (
                  <li key={t.id} className="flex items-center gap-3 py-2 text-sm">
                    <PayeeAvatar t={t} />
                    <div className="min-w-0 flex-1">
                      <Payee t={t} />
                    </div>
                    <div className="flex flex-col items-end gap-0.5">
                      <Amount t={t} />
                      <span className="text-xs text-muted-foreground">{formatDay(t.bookingDate)}</span>
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </CardContent>
        </Card>
      </div>
    </div>
  )
}
