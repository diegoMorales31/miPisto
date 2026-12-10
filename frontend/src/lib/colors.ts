/** Category colours come from the database (e.g. "#E4572E"); the UI shows soft pastel versions of them. */

function parseHex(hex: string): [number, number, number] | null {
  const m = /^#?([0-9a-f]{6})$/i.exec(hex.trim())
  if (!m) return null
  const n = parseInt(m[1], 16)
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255]
}

const toHex = (rgb: number[]) => '#' + rgb.map((v) => Math.round(v).toString(16).padStart(2, '0')).join('')

/**
 * Mixes a colour with white: amount 0 keeps it, 1 gives white. 0.45 turns a category colour into the
 * mockups' pastel (pink, sage, butter yellow, lavender) while keeping its hue recognisable.
 */
export function pastel(hex: string | null | undefined, amount = 0.45): string {
  const rgb = parseHex(hex ?? '')
  if (!rgb) return '#d9d9d9'
  return toHex(rgb.map((c) => c + (255 - c) * amount))
}

/** Initial shown in a transaction's round avatar: first letter of the payee, "?" when there is none. */
export function initial(name: string | null | undefined): string {
  const letter = (name ?? '').trim().match(/\p{L}|\p{N}/u)
  return letter ? letter[0].toUpperCase() : '?'
}
