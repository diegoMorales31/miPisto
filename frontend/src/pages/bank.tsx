import { CheckCircle2Icon, ExternalLinkIcon, LandmarkIcon, UnplugIcon } from 'lucide-react'
import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router'
import { toast } from 'sonner'
import { PageHeader } from '@/components/page-header'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'
import { useBankOverview, useBanks, useDisconnectBank } from '@/hooks/queries'
import { api } from '@/lib/api'
import type { BankConnection } from '@/lib/types'

/** The server sends the browser back here after the bank login with ?connected=… or ?error=…. */
function useCallbackMessage() {
  const [params, setParams] = useSearchParams()
  useEffect(() => {
    const connected = params.get('connected')
    const error = params.get('error')
    if (connected === null && error === null) return
    if (error) toast.error('The bank connection did not complete', { description: error })
    else {
      const imported = params.get('imported') ?? '0'
      toast.success('Bank connected', {
        description: `${connected} account(s) linked, ${imported} new transaction(s) imported.`,
      })
      const notice = params.get('notice')
      if (notice) toast.warning('Not everything could be updated', { description: notice, duration: 10_000 })
    }
    setParams({}, { replace: true })
  }, [params, setParams])
}

function ConnectionCard({ c, onDisconnect }: { c: BankConnection; onDisconnect: () => void }) {
  const badge = c.expired ? (
    <Badge variant="destructive">Access expired</Badge>
  ) : c.expiringSoon ? (
    <Badge variant="outline">{c.daysLeft} days left</Badge>
  ) : (
    <Badge variant="secondary">
      <CheckCircle2Icon className="text-positive" /> Active · {c.daysLeft} days left
    </Badge>
  )
  return (
    <Card size="sm">
      <CardHeader>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <CardTitle className="flex items-center gap-2"><LandmarkIcon className="size-4 text-muted-foreground" />{c.bankName}</CardTitle>
          {badge}
        </div>
        {c.expired ? (
          <CardDescription>Your bank ended access, so new transactions and your balance can't be read. Reconnect below to keep syncing.</CardDescription>
        ) : c.expiringSoon ? (
          <CardDescription>Banks allow access for at most 180 days. Reconnect below to keep syncing.</CardDescription>
        ) : null}
      </CardHeader>
      <CardContent className="flex flex-wrap items-end justify-between gap-2">
        <ul className="flex flex-col gap-1 text-sm text-muted-foreground">
          {c.accounts.map((a) => <li key={a} className="tabular">{a}</li>)}
        </ul>
        <Button variant="ghost" size="sm" onClick={onDisconnect}>
          <UnplugIcon data-icon="inline-start" /> Disconnect
        </Button>
      </CardContent>
    </Card>
  )
}

export function BankPage() {
  useCallbackMessage()
  const overview = useBankOverview()
  const configured = overview.data?.configured ?? false
  const banks = useBanks(configured)
  const [bank, setBank] = useState<string | null>(null)
  const [connecting, setConnecting] = useState(false)
  const [disconnecting, setDisconnecting] = useState<BankConnection | null>(null)
  const disconnect = useDisconnectBank()

  const connect = async () => {
    if (!bank) return
    setConnecting(true)
    try {
      const { url } = await api.post<{ url: string }>('/api/bank/connect', { bankName: bank })
      window.location.assign(url)
    } catch (e) {
      toast.error('Could not start the bank login', { description: (e as Error).message })
      setConnecting(false)
    }
  }

  const items = (banks.data ?? []).map((b) => ({ value: b.name, label: b.beta ? `${b.name} (beta)` : b.name }))

  return (
    <div className="flex max-w-3xl flex-col gap-6">
      <PageHeader
        title="Bank"
        description="MiPisto reads your accounts through Enable Banking, a licensed provider. It never sees your bank password."
      />

      {overview.isPending ? (
        <Skeleton className="h-28 w-full" />
      ) : !configured ? (
        <Card>
          <CardHeader>
            <CardTitle>Enable Banking is not set up</CardTitle>
            <CardDescription>
              Add your application ID and key path to <code>config/application.yml</code> (see the README), then restart the app.
            </CardDescription>
          </CardHeader>
        </Card>
      ) : (
        <>
          <section className="flex flex-col gap-3" aria-labelledby="connected-heading">
            <h2 id="connected-heading" className="text-sm font-medium text-muted-foreground">Connected banks</h2>
            {overview.data!.connections.length === 0 ? (
              <p className="text-sm text-muted-foreground">No bank connected yet.</p>
            ) : (
              overview.data!.connections.map((c) => (
                <ConnectionCard key={c.id} c={c} onDisconnect={() => setDisconnecting(c)} />
              ))
            )}
          </section>

          <Card>
            <CardHeader>
              <CardTitle>Connect a bank</CardTitle>
              <CardDescription>You will log in on your bank's own page and come straight back here.</CardDescription>
            </CardHeader>
            <CardContent>
              {banks.isError ? (
                <p className="text-sm text-destructive">{banks.error.message}</p>
              ) : (
                <div className="flex flex-col gap-2 sm:flex-row">
                  <Select items={items} value={bank} onValueChange={(v) => setBank(v)} disabled={banks.isPending}>
                    <SelectTrigger className="w-full sm:w-72" aria-label="Bank">
                      <SelectValue placeholder={banks.isPending ? 'Loading banks…' : 'Choose your bank'} />
                    </SelectTrigger>
                    <SelectContent alignItemWithTrigger={false} className="max-h-80">
                      {items.map((b) => (
                        <SelectItem key={b.value} value={b.value}>{b.label}</SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <Button onClick={() => void connect()} disabled={!bank || connecting}>
                    {connecting ? 'Opening your bank…' : 'Connect'}
                    <ExternalLinkIcon data-icon="inline-end" />
                  </Button>
                </div>
              )}
            </CardContent>
          </Card>
        </>
      )}

      <Dialog open={disconnecting !== null} onOpenChange={(o) => !o && setDisconnecting(null)}>
        <DialogContent className="sm:max-w-sm">
          <DialogHeader>
            <DialogTitle>Disconnect {disconnecting?.bankName}?</DialogTitle>
            <DialogDescription>
              MiPisto stops reading its accounts and its balance leaves your totals. Transactions already imported
              stay. You can connect again anytime.
            </DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <Button variant="outline" onClick={() => setDisconnecting(null)}>Cancel</Button>
            <Button
              variant="destructive"
              disabled={disconnect.isPending}
              onClick={() => disconnecting && disconnect.mutate(disconnecting, { onSuccess: () => setDisconnecting(null) })}
            >
              Disconnect
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  )
}
