import { describe, expect, it } from 'vitest'
import { AUTO_SYNC_INTERVAL_MS, shouldAutoSync } from './auto-sync'

describe('shouldAutoSync', () => {
  const now = Date.parse('2026-12-14T10:00:00Z')

  it('syncs on the first load', () => {
    expect(shouldAutoSync(null, now)).toBe(true)
  })

  it('waits 15 minutes between automatic syncs', () => {
    expect(shouldAutoSync(now - AUTO_SYNC_INTERVAL_MS + 1, now)).toBe(false)
    expect(shouldAutoSync(now - AUTO_SYNC_INTERVAL_MS, now)).toBe(true)
  })
})
