import { RefreshCwIcon } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { useSync } from '@/hooks/queries'
import { cn } from '@/lib/utils'

export function SyncButton() {
  const sync = useSync()
  return (
    <Button onClick={() => sync.mutate()} disabled={sync.isPending}>
      <RefreshCwIcon className={cn(sync.isPending && 'animate-spin')} data-icon="inline-start" />
      {sync.isPending ? 'Syncing…' : 'Sync'}
    </Button>
  )
}
