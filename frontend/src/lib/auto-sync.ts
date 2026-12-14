/** Opening the app (or coming back to the tab) syncs at most this often; the server applies the same rule. */
export const AUTO_SYNC_INTERVAL_MS = 15 * 60 * 1000

/** Whether to sync now, given when the app last tried (ms since epoch, null = not yet this page load). */
export function shouldAutoSync(lastAttempt: number | null, now: number): boolean {
  return lastAttempt === null || now - lastAttempt >= AUTO_SYNC_INTERVAL_MS
}
