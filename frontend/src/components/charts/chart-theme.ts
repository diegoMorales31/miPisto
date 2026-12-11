import { ArcElement, BarElement, CategoryScale, Chart, Legend, LinearScale, Tooltip } from 'chart.js'
import { useMemo, useSyncExternalStore } from 'react'

Chart.register(ArcElement, BarElement, CategoryScale, LinearScale, Tooltip, Legend)

function cssVar(name: string): string {
  return getComputedStyle(document.documentElement).getPropertyValue(name).trim()
}

let probe: CanvasRenderingContext2D | null = null

/**
 * The theme uses oklch() colours; Chart.js's colour helper only understands hex/rgb/hsl
 * (it needs them for hover shades), so paint the colour once and read back plain rgba.
 */
function toRgba(color: string): string {
  probe ??= document.createElement('canvas').getContext('2d', { willReadFrequently: true })
  if (!probe || !color) return color
  probe.clearRect(0, 0, 1, 1)
  probe.fillStyle = color
  probe.fillRect(0, 0, 1, 1)
  const [r, g, b, a] = probe.getImageData(0, 0, 1, 1).data
  return `rgba(${r}, ${g}, ${b}, ${(a / 255).toFixed(3)})`
}

const colorVar = (name: string) => toRgba(cssVar(name))

/**
 * The page's light/dark state as next-themes actually applied it: the class on <html>.
 * next-themes updates its React state first and swaps the class a moment later, so reading the CSS
 * colours when `resolvedTheme` changes gets the previous theme's values. Watching the class itself
 * means the colours are re-read only after the new theme is really on the page.
 */
function subscribeToThemeClass(onChange: () => void) {
  const observer = new MutationObserver(onChange)
  observer.observe(document.documentElement, { attributes: true, attributeFilter: ['class', 'style'] })
  return () => observer.disconnect()
}
const themeClass = () => document.documentElement.className

/** Theme colours for Chart.js (canvas does not follow CSS on its own), re-read after every theme switch. */
export function useChartTheme() {
  const appliedTheme = useSyncExternalStore(subscribeToThemeClass, themeClass)
  return useMemo(
    () => ({
      text: colorVar('--muted-foreground'),
      grid: colorVar('--border'),
      card: colorVar('--card'),
      positive: colorVar('--positive'),
      negative: colorVar('--negative'),
      income: colorVar('--chart-income'),
      spent: colorVar('--chart-spent'),
      track: colorVar('--chart-track'),
      neutral: colorVar('--chart-neutral'),
      foreground: colorVar('--card-foreground'),
      font: { family: "'Geist Variable', system-ui, sans-serif", size: 12 },
    }),
    // appliedTheme is the trigger: the values come from the DOM, not from React state
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [appliedTheme],
  )
}
