import { describe, expect, it } from 'vitest'
import { initial, pastel } from './colors'

describe('pastel', () => {
  it('mixes towards white and keeps the hue', () => {
    expect(pastel('#000000', 0.5)).toBe('#808080')
    expect(pastel('#E4572E', 0)).toBe('#e4572e')
    expect(pastel('#ff0000', 0.45)).toBe('#ff7373')
  })
  it('falls back to a neutral grey for missing or malformed colours', () => {
    expect(pastel(null)).toBe('#d9d9d9')
    expect(pastel('red')).toBe('#d9d9d9')
  })
})

describe('initial', () => {
  it('takes the first letter or digit of the payee', () => {
    expect(initial('mercadona')).toBe('M')
    expect(initial('  "Ñandú" shop')).toBe('Ñ')
    expect(initial('7-Eleven')).toBe('7')
    expect(initial('')).toBe('?')
    expect(initial(null)).toBe('?')
  })
})
