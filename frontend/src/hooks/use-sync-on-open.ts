import { useEffect, useRef } from 'react'
import { useAutoSync } from '@/hooks/queries'
import { shouldAutoSync } from '@/lib/auto-sync'

/**
 * Syncs when the app opens and when the user comes back to the tab after a while, so the data is fresh
 * without pressing Sync. The server skips the bank when the last sync is recent, so this stays cheap.
 */
export function useSyncOnOpen() {
  const { mutate } = useAutoSync()
  const lastAttempt = useRef<number | null>(null)

  useEffect(() => {
    const maybeSync = () => {
      if (document.visibilityState !== 'visible') return
      const now = Date.now()
      if (!shouldAutoSync(lastAttempt.current, now)) return
      lastAttempt.current = now
      mutate()
    }
    maybeSync()
    document.addEventListener('visibilitychange', maybeSync)
    return () => document.removeEventListener('visibilitychange', maybeSync)
  }, [mutate])
}
