import { describe, expect, it } from 'vitest'
import { categoryChangeMessage, totalsByCurrency } from './categories'

describe('categoryChangeMessage', () => {
  it('says how many others changed, or that none did', () => {
    expect(categoryChangeMessage({ alsoChanged: 3, ruleLearned: true })).toMatch(/^3 similar transactions changed too\./)
    expect(categoryChangeMessage({ alsoChanged: 1, ruleLearned: true })).toMatch(/^1 similar transaction changed too\./)
    expect(categoryChangeMessage({ alsoChanged: 0, ruleLearned: true })).toBe('New ones like it will be sorted the same way.')
    expect(categoryChangeMessage({ alsoChanged: 0, ruleLearned: false })).toBe('Only this transaction changes.')
  })
})

describe('totalsByCurrency', () => {
  it('keeps currencies apart, euros first', () => {
    expect(totalsByCurrency([{ amount: -100, currency: 'USD' }, { amount: -10, currency: 'EUR' }, { amount: 4, currency: 'EUR' }]))
      .toEqual([['EUR', -6], ['USD', -100]])
  })
})
