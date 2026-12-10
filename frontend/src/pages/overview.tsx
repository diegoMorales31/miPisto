import { ArrowRightIcon, LandmarkIcon } from 'lucide-react'
import { Link } from 'react-router'
import { CategoryDot } from '@/components/category-dot'
import { CategoryDoughnut } from '@/components/charts/category-doughnut'
import { TrendBar } from '@/components/charts/trend-bar'
import { MonthSwitcher, useMonth } from '@/components/month-switcher'
import { PageHeader } from '@/components/page-header'
import { SyncButton } from '@/components/sync-button'
import { Amount, Payee } from '@/components/transaction-row-parts'
import { buttonVariants } from '@/components/ui/button'
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { useBalance, useSummary, useTransactions } from '@/hooks/queries'
import { percentages } from '@/lib/chart-data'
import { formatDateTime, formatDay, formatMoney, formatSignedMoney } from '@/lib/format'
import { cn } from '@/lib/utils'

function Stat({ label, value, hint, tone }: { label: string; value?: string; hint?: React.ReactNode; tone?: 'positive' | 'negative' }) {
  return (
    <Card size="sm">
      <CardHeader>
        <CardDescription>{label}</CardDescription>
        {value === undefined ? (
          <Skeleton className="h-7 w-32" />
        ) : (
          <CardTitle className={cn('tabular text-2xl font-semibold', tone === 'positive' && 'text-positive', tone === 'negative' && 'text-negative')}>
            {value}
          </CardTitle>
        )}
        {hint && <div className="text-xs text-muted-foreground">{hint}</div>}
      </CardHeader>
    </Card>
  )
}

function BalanceStat() {
  const balance = useBalance()
  if (balance.isPending) return <Stat label="Balance" />
  const data = balance.data
  if (!data || data.empty) {
    return (
      <Stat
        label="Balance"
        value="—"
        hint={
          <Link to="/bank" className="inline-flex items-center gap-1 font-medium text-primary hover:underline">
            <LandmarkIcon className="size-3" /> Connect your bank
          </Link>
        }
      />
    )
  }
  const totals = Object.entries(data.totals)
  return (
    <Stat
      label={data.accounts.length > 1 ? `Balance · ${data.accounts.length} accounts` : 'Balance'}
      value={totals.map(([currency, amount]) => formatMoney(amount, currency)).join(' · ')}
      hint={data.updatedAt ? `Updated ${formatDateTime(data.updatedAt)}` : undefined}
    />
  )
}

export function OverviewPage() {
  const [month] = useMonth()
  const summary = useSummary(month)
  const transactions = useTransactions(month)
  const s = summary.data
  const recent = transactions.data?.transactions.slice(0, 6) ?? []
  const shares = percentages(s?.byCategory.map((c) => c.amount) ?? [])

  return (
    <div className="flex flex-col gap-6">
      <PageHeader title="Overview" description="Where your money went this month." actions={<><MonthSwitcher /><SyncButton /></>} />

      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <BalanceStat />
        <Stat label="Spent" value={s && formatMoney(s.spent)} />
        <Stat label="Income" value={s && formatMoney(s.income)} />
        <Stat label="Net" value={s && formatSignedMoney(s.net)} tone={s ? (s.net >= 0 ? 'positive' : 'negative') : undefined} />
      </div>

      <div className="grid gap-4 lg:grid-cols-5">
        <Card className="lg:col-span-2">
          <CardHeader>
            <CardTitle>By category</CardTitle>
            <CardDescription>Spending only; income and transfers are left out.</CardDescription>
          </CardHeader>
          <CardContent>
            {!s ? (
              <Skeleton className="mx-auto aspect-square w-full max-w-60 rounded-full" />
            ) : s.byCategory.length === 0 ? (
              <p className="py-10 text-center text-sm text-muted-foreground">Nothing spent this month yet.</p>
            ) : (
              <div className="flex flex-col gap-5">
                <CategoryDoughnut categories={s.byCategory} total={s.spent} />
                <ul className="flex flex-col gap-1">
                  {s.byCategory.map((c, i) => (
                    <li key={c.categoryId ?? c.name}>
                      <Link
                        to={`/transactions?month=${month}${c.categoryId ? `&category=${c.categoryId}` : ''}`}
                        className="flex items-center gap-2 rounded-md px-2 py-1.5 text-sm hover:bg-muted"
                      >
                        <CategoryDot color={c.color} />
                        <span className="min-w-0 flex-1 truncate">{c.name}</span>
                        <span className="w-10 text-right text-xs text-muted-foreground tabular">{shares[i]}%</span>
                        <span className="w-24 text-right font-medium tabular">{formatMoney(c.amount)}</span>
                      </Link>
                    </li>
                  ))}
                </ul>
              </div>
            )}
          </CardContent>
        </Card>

        <div className="flex flex-col gap-4 lg:col-span-3">
          <Card>
            <CardHeader>
              <CardTitle>Last 6 months</CardTitle>
              <CardDescription>Income against spending, month by month.</CardDescription>
            </CardHeader>
            <CardContent>{s ? <TrendBar trend={s.trend} /> : <Skeleton className="h-64 w-full" />}</CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Latest transactions</CardTitle>
              <CardAction>
                <Link to={`/transactions${month ? `?month=${month}` : ''}`} className={buttonVariants({ variant: 'ghost', size: 'sm' })}>
                  See all <ArrowRightIcon data-icon="inline-end" />
                </Link>
              </CardAction>
            </CardHeader>
            <CardContent>
              {transactions.isPending ? (
                <div className="flex flex-col gap-2">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-9 w-full" />)}</div>
              ) : recent.length === 0 ? (
                <p className="py-6 text-center text-sm text-muted-foreground">No transactions this month. Press Sync to import.</p>
              ) : (
                <ul className="divide-y">
                  {recent.map((t) => (
                    <li key={t.id} className="flex items-center gap-3 py-2.5 text-sm">
                      <span className="w-12 shrink-0 text-xs text-muted-foreground">{formatDay(t.bookingDate)}</span>
                      <CategoryDot color={t.categoryColor} />
                      <div className="min-w-0 flex-1"><Payee t={t} /></div>
                      <Amount t={t} />
                    </li>
                  ))}
                </ul>
              )}
            </CardContent>
          </Card>
        </div>
      </div>
    </div>
  )
}
