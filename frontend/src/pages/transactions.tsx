import { SearchIcon, XIcon } from 'lucide-react'
import { useMemo, useState } from 'react'
import { useSearchParams } from 'react-router'
import { CategoryDot } from '@/components/category-dot'
import { MonthSwitcher, useMonth } from '@/components/month-switcher'
import { PageHeader } from '@/components/page-header'
import { SyncButton } from '@/components/sync-button'
import { Amount, CategoryPicker, Payee, PayeeAvatar } from '@/components/transaction-row-parts'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { useCategories, useTransactions } from '@/hooks/queries'
import { totalsByCurrency } from '@/lib/categories'
import { formatDay, formatMoney } from '@/lib/format'

const ALL = 'all'

export function TransactionsPage() {
  const [month] = useMonth()
  const [params, setParams] = useSearchParams()
  const [search, setSearch] = useState('')
  const category = params.get('category') ?? ALL
  const transactions = useTransactions(month)
  const categories = useCategories()

  const setCategory = (value: string) =>
    setParams((p) => {
      const copy = new URLSearchParams(p)
      if (value === ALL) copy.delete('category')
      else copy.set('category', value)
      return copy
    })

  const rows = useMemo(() => {
    const needle = search.trim().toLowerCase()
    return (transactions.data?.transactions ?? []).filter(
      (t) =>
        (category === ALL || String(t.categoryId) === category) &&
        (!needle || `${t.merchant ?? ''} ${t.description}`.toLowerCase().includes(needle)),
    )
  }, [transactions.data, category, search])

  const filtered = category !== ALL || search.trim() !== ''
  const filteredTotals = totalsByCurrency(rows)
  const categoryItems = [
    { value: ALL, label: 'All categories' },
    ...(categories.data ?? []).map((c) => ({ value: String(c.id), label: c.name })),
  ]

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title="Transactions"
        description="Change a category and MiPisto remembers it for the same shop."
        actions={<><MonthSwitcher /><SyncButton /></>}
      />

      <div className="flex flex-col gap-2 sm:flex-row sm:items-center">
        <div className="relative sm:max-w-xs sm:flex-1">
          <SearchIcon className="pointer-events-none absolute top-1/2 left-2.5 size-4 -translate-y-1/2 text-muted-foreground" />
          <Input
            id="transaction-search"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search shop or description"
            className="pl-8"
            aria-label="Search transactions"
          />
        </div>
        <Select items={categoryItems} value={category} onValueChange={(v) => setCategory(v ?? ALL)}>
          <SelectTrigger className="w-full sm:w-52" aria-label="Filter by category">
            <SelectValue />
          </SelectTrigger>
          <SelectContent alignItemWithTrigger={false}>
            <SelectItem value={ALL}>All categories</SelectItem>
            {(categories.data ?? []).map((c) => (
              <SelectItem key={c.id} value={String(c.id)}>
                <CategoryDot color={c.color} />
                {c.name}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
        {filtered && (
          <Button variant="ghost" size="sm" onClick={() => { setSearch(''); setCategory(ALL) }}>
            <XIcon data-icon="inline-start" /> Clear
          </Button>
        )}
        <span className="text-sm text-muted-foreground sm:ml-auto">
          {rows.length} transaction{rows.length === 1 ? '' : 's'}
          {filtered && rows.length > 0 && <> · <span className="tabular">{filteredTotals.map(([currency, amount]) => formatMoney(amount, currency)).join(' · ')}</span></>}
        </span>
      </div>

      <Card className="overflow-hidden py-0">
        <CardContent className="px-0">
          {transactions.isPending ? (
            <div className="flex flex-col gap-2 p-4">{[0, 1, 2, 3, 4].map((i) => <Skeleton key={i} className="h-10 w-full" />)}</div>
          ) : transactions.isError ? (
            <p className="p-10 text-center text-sm text-destructive">{transactions.error.message}</p>
          ) : rows.length === 0 ? (
            <div className="p-10 text-center text-sm text-muted-foreground">
              {filtered ? 'Nothing matches these filters.' : 'No transactions this month. Press Sync to import the latest from your bank.'}
            </div>
          ) : (
            <>
              {/* Phones: stacked rows */}
              <ul className="divide-y sm:hidden">
                {rows.map((t) => (
                  <li key={t.id} className="flex flex-col gap-2 px-4 py-3 text-sm">
                    <div className="flex items-center gap-3">
                      <PayeeAvatar t={t} />
                      <div className="min-w-0 flex-1"><Payee t={t} /></div>
                      <Amount t={t} />
                    </div>
                    <div className="flex items-center justify-between gap-3">
                      <span className="text-xs text-muted-foreground">{formatDay(t.bookingDate)}</span>
                      <CategoryPicker t={t} />
                    </div>
                  </li>
                ))}
              </ul>
              {/* Tablets and up: table */}
              <Table className="hidden sm:table">
                <TableHeader>
                  <TableRow>
                    <TableHead className="w-20 pl-4">Date</TableHead>
                    <TableHead>Payee</TableHead>
                    <TableHead className="w-52">Category</TableHead>
                    <TableHead className="w-32 pr-4 text-right">Amount</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {rows.map((t) => (
                    <TableRow key={t.id}>
                      <TableCell className="pl-4 text-muted-foreground">{formatDay(t.bookingDate)}</TableCell>
                      <TableCell className="max-w-0">
                        <div className="flex items-center gap-3"><PayeeAvatar t={t} /><div className="min-w-0 flex-1"><Payee t={t} /></div></div>
                      </TableCell>
                      <TableCell><CategoryPicker t={t} /></TableCell>
                      <TableCell className="pr-4 text-right"><Amount t={t} /></TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </>
          )}
        </CardContent>
      </Card>
    </div>
  )
}
