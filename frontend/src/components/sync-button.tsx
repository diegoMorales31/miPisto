import { useIsMutating } from '@tanstack/react-query'
import { RefreshCwIcon } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { SYNC_KEY, useSync } from '@/hooks/queries'
import { cn } from '@/lib/utils'

export function SyncButton() {
  const sync = useSync()
  // Also busy while the app syncs by itself on opening.
  const running = useIsMutating({ mutationKey: SYNC_KEY }) > 0
  return (
    <Button onClick={() => sync.mutate()} disabled={running}>
      <RefreshCwIcon className={cn(running && 'animate-spin')} data-icon="inline-start" />
      {running ? 'Syncing…' : 'Sync'}
    </Button>
  )
}
