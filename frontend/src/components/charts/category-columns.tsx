import { pastel } from '@/lib/colors'
import type { Plugin } from 'chart.js'
import { Bar } from 'react-chartjs-2'
import { categorySlices, percentages } from '@/lib/chart-data'
import { formatMoney } from '@/lib/format'
import type { CategoryTotal } from '@/lib/types'
import { useChartTheme } from './chart-theme'

/** How far category colours are mixed towards white: the same softening as the category dots. */
const CATEGORY_SOFTEN = 0.3

/** Columns shown at most; the rest is folded into "Other", as in the mockup's five columns. */
const MAX_COLUMNS = 5

/** Writes each category's share above its column (Chart.js has no built-in value labels). */
const percentLabels = (labels: string[], color: string, font: string): Plugin<'bar'> => ({
  id: 'percentLabels',
  afterDatasetsDraw(chart) {
    const track = chart.getDatasetMeta(0)
    const { ctx } = chart
    ctx.save()
    ctx.fillStyle = color
    ctx.font = `500 12px ${font}`
    ctx.textAlign = 'center'
    ctx.textBaseline = 'top'
    track.data.forEach((bar, i) => {
      const { x, y } = bar.getProps(['x', 'y'], true)
      ctx.fillText(labels[i], x, y + 10)
    })
    ctx.restore()
  },
})

/**
 * "Spending report": one rounded column per category, a soft track behind it, filled to its share of
 * the month's spending, percentage on top and name below. Each category keeps its own (softened) colour,
 * the same as its dot in the transaction list, so a category looks the same everywhere.
 */
export function CategoryColumns({ categories }: { categories: CategoryTotal[] }) {
  const theme = useChartTheme()
  const slices = categorySlices(categories, MAX_COLUMNS)
  const shares = percentages(slices.map((s) => s.amount))
  // Each category in its own colour, softened like its dot elsewhere; "Other" is a mix, so it stays neutral.
  const colors = slices.map((s) => (s.name === 'Other' ? theme.neutral : pastel(s.color, CATEGORY_SOFTEN)))
  // Leave room under the label inside the track: the fill never reaches the very top.
  const fill = shares.map((p) => Math.max(p * 0.8, p > 0 ? 6 : 0))

  return (
    <div className="flex flex-col gap-4">
      <div className="h-40 w-full">
        <Bar
          aria-label="Share of spending per category"
          data={{
            labels: slices.map((s) => s.name),
            datasets: [
              {
                label: 'track',
                data: slices.map(() => 100),
                backgroundColor: theme.track,
                borderRadius: 16,
                borderSkipped: false,
                grouped: false,
                order: 2,
                barPercentage: 0.86,
                categoryPercentage: 1,
              },
              {
                label: 'Share',
                data: fill,
                backgroundColor: colors,
                borderRadius: 14,
                borderSkipped: false,
                grouped: false,
                order: 1,
                barPercentage: 0.86,
                categoryPercentage: 1,
              },
            ],
          }}
          options={{
            maintainAspectRatio: false,
            animation: { duration: 500 },
            events: [],
            scales: {
              x: {
                grid: { display: false },
                border: { display: false },
                ticks: { color: theme.text, font: { ...theme.font, size: 11 }, autoSkip: false, maxRotation: 0,
                  callback: (_, i) => { const n = slices[i]?.name ?? ''; return n.length > 9 ? n.slice(0, 8) + '…' : n } },
              },
              y: { display: false, min: 0, max: 100 },
            },
            plugins: { legend: { display: false }, tooltip: { enabled: false } },
          }}
          plugins={[percentLabels(shares.map((p) => `${p}%`), theme.text, theme.font.family)]}
        />
      </div>
      {/* Compact legend: the share is already on each column, so name and amount only, two per row. */}
      <ul className="grid grid-cols-2 gap-x-3 gap-y-1.5 text-xs sm:gap-x-4 sm:text-sm">
        {slices.map((s, i) => (
          <li key={s.categoryId ?? s.name} className="flex min-w-0 items-center gap-1.5" title={`${s.name}: ${shares[i]}%`}>
            <span aria-hidden className="size-2.5 shrink-0 rounded-[3px] ring-1 ring-foreground/10" style={{ backgroundColor: colors[i] }} />
            <span className="min-w-0 flex-1 truncate">{s.name}</span>
            <span className="shrink-0 font-medium tabular">{formatMoney(s.amount)}</span>
          </li>
        ))}
      </ul>
    </div>
  )
}
