import { ArcElement, BarElement, CategoryScale, Chart, Legend, LinearScale, Tooltip } from 'chart.js'
import { useTheme } from 'next-themes'
import { useMemo } from 'react'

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

/** Theme colours for Chart.js, re-read when the theme changes (canvas does not follow CSS on its own). */
export function useChartTheme() {
  const { resolvedTheme } = useTheme()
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
      foreground: colorVar('--card-foreground'),
      font: { family: "'Geist Variable', system-ui, sans-serif", size: 12 },
    }),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [resolvedTheme],
  )
}
